/**
 * Tickets API. Raising a ticket and every step go as a form (multipart): text fields plus the
 * screenshots ("images") and one voice message ("audio"). Screenshots and voice messages need the
 * sign-in, so the screens fetch them as files rather than link to them.
 */
import { baseApi } from '@/app/baseApi';
import type { ApiResponse } from '@/types/api.types';
import type {
  RaiseTicketBody,
  TicketDetail,
  TicketFeed,
  TicketFiles,
  TicketList,
  TicketPriority,
  TicketKind,
  TicketStepBody,
} from './types';

const unwrap = <T,>(fallback: string) => (r: ApiResponse<T>): T => {
  if (r.success) {return r.data as T;}
  throw new Error(r.message || fallback);
};

// LIST = the list and the bell; each ticket has its own tag so a step refreshes only that one.
const api = baseApi.enhanceEndpoints({ addTagTypes: ['Tickets'] });
const LIST = { type: 'Tickets', id: 'LIST' } as const;
const one = (id: number) => ({ type: 'Tickets', id } as const);

/** The browser names a recording by its type; the server reads the real type from the bytes. */
const audioName = (b: Blob) => (b.type.includes('mp4') ? 'voice.m4a' : b.type.includes('ogg') ? 'voice.ogg' : 'voice.webm');

const appendFiles = (form: FormData, files: TicketFiles) => {
  files.images.forEach((img, i) => form.append('images', img, `screenshot-${i + 1}.jpg`));
  if (files.audio) {
    form.append('audio', files.audio, audioName(files.audio));
    if (files.audioSeconds !== null && files.audioSeconds !== undefined) {form.append('audioSeconds', String(Math.round(files.audioSeconds)));}
  }
};

export const ticketsAPI = api.injectEndpoints({
  endpoints: (builder) => ({
    getTickets: builder.query<TicketList, void>({
      query: () => '/tickets',
      transformResponse: unwrap<TicketList>('Failed to load the tickets'),
      providesTags: [LIST],
    }),
    getTicketFeed: builder.query<TicketFeed, void>({
      query: () => '/tickets/feed',
      transformResponse: unwrap<TicketFeed>('Failed to load ticket news'),
      providesTags: [LIST],
    }),
    getTicket: builder.query<TicketDetail, number>({
      query: (id) => `/tickets/${id}`,
      transformResponse: unwrap<TicketDetail>('Failed to load the ticket'),
      providesTags: (_r, _e, id) => [one(id)],
    }),
    raiseTicket: builder.mutation<TicketDetail, RaiseTicketBody>({
      query: (b) => {
        const form = new FormData();
        form.append('kind', b.kind);
        form.append('title', b.title);
        form.append('priority', b.priority);
        if (b.page) {form.append('page', b.page);}
        if (b.body) {form.append('body', b.body);}
        appendFiles(form, b);
        return { url: '/tickets', method: 'POST', body: form, headers: { 'X-Skip-Json-Content-Type': 'true' } };
      },
      transformResponse: unwrap<TicketDetail>('Could not raise the ticket'),
      invalidatesTags: [LIST],
    }),
    ticketStep: builder.mutation<TicketDetail, TicketStepBody>({
      query: ({ id, action, body, ...files }) => {
        const form = new FormData();
        if (action) {form.append('action', action);}
        if (body) {form.append('body', body);}
        appendFiles(form, files);
        return { url: `/tickets/${id}/entries`, method: 'POST', body: form, headers: { 'X-Skip-Json-Content-Type': 'true' } };
      },
      transformResponse: unwrap<TicketDetail>('Could not save'),
      // The answer is the whole ticket: put it in place at once, then refresh the list and the bell.
      async onQueryStarted({ id }, { dispatch, queryFulfilled }) {
        try {
          const { data } = await queryFulfilled;
          dispatch(ticketsAPI.util.upsertQueryData('getTicket', id, data));
        } catch {
          // The screen shows the error.
        }
      },
      // Refused (someone else moved it meanwhile): read the ticket again, so the buttons match.
      invalidatesTags: (_r, error, { id }) => (error ? [LIST, one(id)] : [LIST]),
    }),
    classifyTicket: builder.mutation<TicketDetail, { id: number; kind?: TicketKind; priority?: TicketPriority }>({
      query: ({ id, ...body }) => ({ url: `/tickets/${id}`, method: 'PUT', body }),
      transformResponse: unwrap<TicketDetail>('Could not change the ticket'),
      async onQueryStarted({ id }, { dispatch, queryFulfilled }) {
        try {
          const { data } = await queryFulfilled;
          dispatch(ticketsAPI.util.upsertQueryData('getTicket', id, data));
        } catch {
          // The screen shows the error.
        }
      },
      invalidatesTags: [LIST],
    }),
    /** Seen up to the newest timeline entry the screen shows. */
    markTicketSeen: builder.mutation<boolean, { id: number; upTo: number }>({
      query: ({ id, upTo }) => ({ url: `/tickets/${id}/seen`, method: 'PUT', params: { upTo } }),
      transformResponse: unwrap<boolean>('Could not mark the ticket as read'),
      invalidatesTags: [LIST],
    }),
    /** A screenshot or voice message as a data URL (it needs the sign-in, so it cannot be linked). */
    getTicketFile: builder.query<string, number>({
      query: (id) => ({
        url: `/tickets/attachments/${id}`,
        responseHandler: async (response) => {
          if (!response.ok) {return response.json().catch(() => null);}
          const blob = await response.blob();
          return new Promise<string>((resolve, reject) => {
            const reader = new FileReader();
            reader.onload = () => resolve(reader.result as string);
            reader.onerror = () => reject(reader.error);
            reader.readAsDataURL(blob);
          });
        },
      }),
      keepUnusedDataFor: 600,
    }),
  }),
});

export const {
  useGetTicketsQuery,
  useGetTicketFeedQuery,
  useGetTicketQuery,
  useRaiseTicketMutation,
  useTicketStepMutation,
  useClassifyTicketMutation,
  useMarkTicketSeenMutation,
  useGetTicketFileQuery,
} = ticketsAPI;

/** The server's message for a refused call, else the fallback. */
export const ticketError = (e: unknown, fallback: string): string => {
  const err = e as { data?: { message?: string }; message?: string } | undefined;
  return err?.data?.message || err?.message || fallback;
};
