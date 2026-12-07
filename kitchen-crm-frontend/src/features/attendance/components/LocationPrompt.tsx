import React from 'react';
import { MapPin, RefreshCw } from 'lucide-react';
import { Modal, ModalBody, ModalFooter } from '@/components/ui/Modal';
import { Button } from '@/components/ui/Button';
import { gpsHelp, phoneKind, type PhoneIssue } from '../location';

/**
 * Shown when the phone gave no location at check-in or check-out: asks the person to turn on GPS
 * (Location) and allow it for the site, with the steps for their phone, and Try again. Going on
 * without a location stays possible, the day is then marked "no location".
 */
export const LocationPrompt: React.FC<{
  issue: PhoneIssue;
  /** The browser's location question was never answered. */
  unanswered?: boolean;
  action: 'in' | 'out';
  /** Looking for the location again. */
  retrying: boolean;
  /** Checking in or out without it. */
  sending: boolean;
  onRetry: () => void;
  onSkip: () => void;
  onClose: () => void;
}> = ({ issue, unanswered, action, retrying, sending, onRetry, onSkip, onClose }) => {
  const help = gpsHelp(issue, phoneKind(typeof navigator === 'undefined' ? '' : navigator.userAgent), unanswered);
  const verb = action === 'in' ? 'Check in' : 'Check out';
  // While looking again (or sending) the question cannot be dismissed: closing it would not stop
  // the check-in or check-out that is already under way.
  const busy = retrying || sending;
  return (
    <Modal
      isOpen
      onClose={busy ? () => {} : onClose}
      title={help.title}
      size="sm"
      showCloseButton={!busy}
      closeOnOverlayClick={!busy}
    >
      <ModalBody>
        <div className="space-y-3 text-[13.5px] text-text-700">
          <div className="flex gap-3 items-start">
            <span
              className="shrink-0 w-9 h-9 rounded-full flex items-center justify-center"
              style={{ background: 'var(--st-potential-bg)', color: 'var(--st-potential-fg)' }}
            >
              <MapPin size={18} />
            </span>
            <p>{help.intro}</p>
          </div>
          {help.steps.length > 0 && (
            <ol className="list-decimal pl-5 space-y-1.5 text-[13px] text-text-900">
              {help.steps.map((s) => (
                <li key={s}>{s}</li>
              ))}
            </ol>
          )}
          <p className="text-[12px] text-text-500">
            Your location is only taken when you {action === 'in' ? 'check in' : 'check out'}, to show whether you were
            at the office. If you go on without it, this {action === 'in' ? 'check-in' : 'check-out'} is marked “no
            location”.
          </p>
        </div>
      </ModalBody>
      <ModalFooter>
        <Button variant="ghost" onClick={onSkip} isLoading={sending} disabled={retrying}>
          {verb} without location
        </Button>
        {issue !== 'UNSUPPORTED' && (
          <Button onClick={onRetry} isLoading={retrying} disabled={sending} leftIcon={<RefreshCw size={14} />}>
            Try again
          </Button>
        )}
      </ModalFooter>
    </Modal>
  );
};
