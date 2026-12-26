/**
 * Register a complaint while the customer is on the phone: find the customer, say what is wrong,
 * add photos they sent or a voice note. Coming from a customer's page, the customer is already set
 * (?customer=ID).
 */
import { useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router-dom';
import toast from 'react-hot-toast';
import { ArrowLeft, Search, X } from 'lucide-react';
import { useGetCustomerByIdQuery, useGetCustomersQuery } from '@/features/customers/customersAPI';
import { serviceError, useRegisterComplaintMutation } from '@/features/service/serviceAPI';
import { CATEGORIES, CATEGORY_LABEL, CHANNELS, CHANNEL_LABEL, TITLE_MAX } from '@/features/service/serviceRules';
import type { ComplaintCategory, ComplaintChannel, ComplaintProjectType } from '@/features/service/types';
import { BODY_MAX, textLength } from '@/features/tickets/ticketRules';
import { TicketFilesInput } from '@/features/tickets/components/TicketFilesInput';
import { useTicketFiles } from '@/features/tickets/components/useTicketFiles';
import { ProjectTypeTags } from '@/features/customers/components/ProjectTypeTags';
import { FIELD, Panel } from '@/features/attendance/components/MonthSwitcher';
import { usePermissions } from '@/features/permissions/usePermissions';
import { NoAccess } from '@/features/permissions/NoAccess';
import { getComplaintRoute, ROUTES } from '@/routes/routes.config';

const label = 'block text-[12.5px] font-semibold text-text-800 mb-1.5';
const chip = (on: boolean) =>
  `inline-flex items-center h-[34px] px-3 rounded-[10px] border text-[12.5px] font-medium transition-colors ${
    on
      ? 'border-primary-600 bg-primary-600/15 text-primary-600'
      : 'border-background-600 bg-background-800 text-text-800 hover:bg-background-700'
  }`;

interface Picked {
  id: number;
  name: string;
  contact?: string;
  place?: string;
  projectTypes: ComplaintProjectType[];
}

/** Find the customer who called by name, phone or place. */
function CustomerPicker({ onPick }: { onPick: (c: Picked) => void }) {
  const [text, setText] = useState('');
  const [query, setQuery] = useState('');
  useEffect(() => {
    const t = setTimeout(() => setQuery(text.trim()), 300);
    return () => clearTimeout(t);
  }, [text]);
  const { data = [], isFetching } = useGetCustomersQuery({ search: query, size: 8 }, { skip: query.length < 2 });
  return (
    <div>
      <div className="relative">
        <Search size={15} className="absolute left-3 top-1/2 -translate-y-1/2 text-text-500 pointer-events-none" />
        <input
          type="search"
          value={text}
          onChange={(e) => setText(e.target.value)}
          placeholder="Type the customer's name or phone"
          aria-label="Find the customer"
          autoFocus
          className={`${FIELD} w-full pl-9`}
        />
      </div>
      {query.length >= 2 && (
        <ul className="m-0 mt-2 p-0 list-none border border-background-600 rounded-[10px] overflow-hidden divide-y divide-background-600">
          {isFetching && data.length === 0 ? (
            <li className="px-3 py-2.5 text-[12.5px] text-text-500">Searching…</li>
          ) : data.length === 0 ? (
            <li className="px-3 py-2.5 text-[12.5px] text-text-500">No customer found.</li>
          ) : (
            data.map((c) => (
              <li key={c.id}>
                <button
                  type="button"
                  onClick={() =>
                    onPick({
                      id: c.id,
                      name: c.name,
                      contact: c.contact,
                      place: c.place || c.address,
                      projectTypes: (c.projectTypes ?? []) as ComplaintProjectType[],
                    })
                  }
                  className="w-full text-left px-3 py-2.5 hover:bg-background-700 transition-colors"
                >
                  <div className="flex flex-wrap items-center gap-2 text-[13px] font-medium text-text-900">
                    {c.name}
                    <ProjectTypeTags types={c.projectTypes} />
                  </div>
                  <div className="text-[12px] text-text-600">
                    {[c.contact, c.place || c.address].filter(Boolean).join(' · ') || '—'}
                  </div>
                </button>
              </li>
            ))
          )}
        </ul>
      )}
    </div>
  );
}

export default function NewComplaintPage() {
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const presetId = Number(params.get('customer') ?? 0) || 0;
  const { can, ready } = usePermissions();
  const { data: preset } = useGetCustomerByIdQuery(presetId, { skip: !presetId });
  const [customer, setCustomer] = useState<Picked | null>(null);
  const [projectType, setProjectType] = useState<ComplaintProjectType | null>(null);
  const [category, setCategory] = useState<ComplaintCategory | null>(null);
  const [title, setTitle] = useState('');
  const [via, setVia] = useState<ComplaintChannel>('PHONE');
  const [body, setBody] = useState('');
  const files = useTicketFiles('photo');
  const [register, { isLoading: saving }] = useRegisterComplaintMutation();

  // The customer from ?customer=ID is put in once; "Change" then really opens the search.
  const presetApplied = useRef(false);
  useEffect(() => {
    if (preset && !presetApplied.current) {
      presetApplied.current = true;
      setCustomer({
        id: preset.id,
        name: preset.name,
        contact: preset.contact,
        place: preset.place || preset.address,
        projectTypes: (preset.projectTypes ?? []) as ComplaintProjectType[],
      });
    }
  }, [preset]);

  // A customer with one kind of project: that one. With both: staff choose (again only when the
  // customer changes, not when the same one is put back).
  const types = useMemo(() => customer?.projectTypes ?? [], [customer]);
  const customerId = customer?.id;
  useEffect(() => {
    setProjectType(types.length === 1 ? types[0] : null);
    // eslint-disable-next-line react-hooks/exhaustive-deps -- by customer, not by object identity
  }, [customerId]);

  const titleLen = textLength(title);
  const bodyLen = textLength(body);
  const busy = saving || files.busy || files.voice.recording;

  if (ready && !can('service.edit')) {
    return <NoAccess what="registering complaints" />;
  }

  const submit = async () => {
    if (busy) {
      return;
    }
    if (!customer) {
      toast.error('Choose the customer who called');
      return;
    }
    if (types.length > 1 && !projectType) {
      toast.error('Is it about the kitchen or the wardrobe?');
      return;
    }
    if (!category) {
      toast.error('Choose what the problem is about');
      return;
    }
    if (titleLen === 0) {
      toast.error('Say in a line what is wrong');
      return;
    }
    if (titleLen > TITLE_MAX || bodyLen > BODY_MAX) {
      return;
    }
    try {
      const saved = await register({
        customerId: customer.id,
        projectType,
        category,
        title: title.trim(),
        reportedVia: via,
        body: body.trim() || undefined,
        ...files.payload(),
      }).unwrap();
      toast.success(`Complaint #${saved.id} registered`);
      navigate(getComplaintRoute(saved.id), { replace: true });
    } catch (e) {
      toast.error(serviceError(e, 'Could not register the complaint'));
    }
  };

  return (
    <div className="w-full max-w-[760px]">
      <button
        type="button"
        onClick={() => navigate(-1)}
        className="mb-3 inline-flex items-center gap-1.5 text-[12.5px] text-text-700 hover:text-text-900"
      >
        <ArrowLeft size={15} />
        Back
      </button>
      <h1 className="m-0 mb-4 text-[22px] font-[650] tracking-[-0.01em] text-text-900">Register complaint</h1>

      <Panel>
        <div className="p-3 sm:p-4 space-y-5" onPaste={files.onPaste}>
          <div>
            <span className={label}>Customer *</span>
            {customer ? (
              <div className="flex items-start gap-2 px-3 py-2.5 rounded-[10px] border border-background-600 bg-background-900">
                <div className="min-w-0 flex-1">
                  <div className="flex flex-wrap items-center gap-2 text-[13.5px] font-semibold text-text-900">
                    {customer.name}
                    <ProjectTypeTags types={customer.projectTypes} />
                  </div>
                  <div className="text-[12px] text-text-600">
                    {[customer.contact, customer.place].filter(Boolean).join(' · ') || '—'}
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => setCustomer(null)}
                  className="shrink-0 inline-flex items-center gap-1 h-8 px-2.5 rounded-[9px] border border-background-600 text-[12px] text-text-700 hover:bg-background-700"
                >
                  <X size={13} /> Change
                </button>
              </div>
            ) : (
              <CustomerPicker onPick={setCustomer} />
            )}
          </div>

          {customer && types.length > 1 && (
            <div>
              <span className={label}>About *</span>
              <div className="flex flex-wrap gap-2">
                {(['KITCHEN', 'WARDROBE'] as const).map((t) => (
                  <button key={t} type="button" onClick={() => setProjectType(t)} className={chip(projectType === t)}>
                    {t === 'KITCHEN' ? 'Kitchen' : 'Wardrobe'}
                  </button>
                ))}
              </div>
            </div>
          )}

          <div>
            <span className={label}>What is it about? *</span>
            <div className="flex flex-wrap gap-2">
              {CATEGORIES.map((c) => (
                <button key={c} type="button" onClick={() => setCategory(c)} className={chip(category === c)}>
                  {CATEGORY_LABEL[c]}
                </button>
              ))}
            </div>
          </div>

          <div>
            <label htmlFor="complaint-title" className={label}>
              What is wrong? *
            </label>
            <input
              id="complaint-title"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="e.g. Drawer channel under the hob is broken"
              aria-invalid={titleLen > TITLE_MAX || undefined}
              className={`${FIELD} w-full`}
            />
            {titleLen > TITLE_MAX && (
              <div className="text-right text-[11.5px]" style={{ color: 'var(--color-error)' }}>
                Too long: remove {titleLen - TITLE_MAX}
              </div>
            )}
          </div>

          <div>
            <label htmlFor="complaint-body" className={label}>
              Details
            </label>
            <textarea
              id="complaint-body"
              value={body}
              onChange={(e) => setBody(e.target.value)}
              rows={4}
              placeholder="What the customer said: since when, which unit, anything they tried…"
              className="w-full min-h-[96px] px-3 py-2.5 rounded-[10px] border border-background-600 bg-background-900 text-text-900 text-[13.5px] leading-relaxed outline-none focus:border-primary-600 transition-colors resize-y"
            />
            {bodyLen > BODY_MAX && (
              <div className="text-right text-[11.5px]" style={{ color: 'var(--color-error)' }}>
                Too long: remove {bodyLen - BODY_MAX}
              </div>
            )}
          </div>

          <div>
            <span className={label}>Photos or a voice note</span>
            <TicketFilesInput files={files} disabled={saving} noun="photo" />
          </div>

          <div>
            <span className={label}>How did they tell us?</span>
            <div className="flex flex-wrap gap-2">
              {CHANNELS.map((c) => (
                <button key={c} type="button" onClick={() => setVia(c)} className={chip(via === c)}>
                  {CHANNEL_LABEL[c]}
                </button>
              ))}
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2 pt-1">
            <button
              type="button"
              onClick={() => void submit()}
              disabled={busy || titleLen > TITLE_MAX || bodyLen > BODY_MAX}
              className="btn-raised-accent inline-flex items-center h-[40px] px-5 rounded-[11px] text-[13.5px] font-semibold disabled:opacity-50"
            >
              {saving ? 'Registering…' : 'Register complaint'}
            </button>
            <button
              type="button"
              onClick={() => navigate(ROUTES.SERVICE)}
              disabled={saving}
              className="inline-flex items-center h-[40px] px-4 rounded-[11px] border border-background-600 text-[13px] font-medium text-text-700 hover:bg-background-700"
            >
              Cancel
            </button>
          </div>
        </div>
      </Panel>
    </div>
  );
}
