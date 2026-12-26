/** Service complaints: list, one complaint, registering, steps and notes, corrections. */
import { baseApi } from '@/app/baseApi';
import type { ApiResponse } from '@/types/api.types';
import type { TicketFiles } from '@/features/tickets/types';
import type {
  ComplaintDetail,
  ComplaintList,
  ComplaintStepBody,
  EditComplaintBody,
  RegisterComplaintBody,
} from './types';

const unwrap = <T,>(fallback: string) => (r: ApiResponse<T>): T => {
  if (r.success) {
    return r.data as T;
  }
  throw new Error(r.message || fallback);
};

const api = baseApi.enhanceEndpoints({ addTagTypes: ['ServiceComplaints'] });
const LIST = { type: 'ServiceComplaints', id: 'LIST' } as const;
const one = (id: number) => ({ type: 'ServiceComplaints', id } as const);

const audioName = (b: Blob) => (b.type.includes('mp4') ? 'voice.m4a' : b.type.includes('ogg') ? 'voice.ogg' : 'voice.webm');

const appendFiles = (form: FormData, files: TicketFiles) => {
  files.images.forEach((img, i) => form.append('images', img, `photo-${i + 1}.jpg`));
  if (files.audio) {
    form.append('audio', files.audio, audioName(files.audio));
    if (files.audioSeconds !== null && files.audioSeconds !== undefined) {
      form.append('audioSeconds', String(Math.round(files.audioSeconds)));
    }
  }
};

export const serviceAPI = api.injectEndpoints({
  endpoints: (builder) => ({
    /** Every complaint, or one customer's. */
    getComplaints: builder.query<ComplaintList, { customerId?: number } | void>({
      query: (arg) => ({
        url: '/service-complaints',
        params: arg && arg.customerId ? { customerId: arg.customerId } : undefined,
      }),
      transformResponse: unwrap<ComplaintList>('Failed to load the complaints'),
      providesTags: [LIST],
    }),
    getComplaint: builder.query<ComplaintDetail, number>({
      query: (id) => `/service-complaints/${id}`,
      transformResponse: unwrap<ComplaintDetail>('Failed to load the complaint'),
      providesTags: (_r, _e, id) => [one(id)],
    }),
    registerComplaint: builder.mutation<ComplaintDetail, RegisterComplaintBody>({
      query: (b) => {
        const form = new FormData();
        form.append('customerId', String(b.customerId));
        if (b.projectType) {
          form.append('projectType', b.projectType);
        }
        form.append('category', b.category);
        form.append('title', b.title);
        form.append('reportedVia', b.reportedVia);
        if (b.body) {
          form.append('body', b.body);
        }
        appendFiles(form, b);
        return { url: '/service-complaints', method: 'POST', body: form, headers: { 'X-Skip-Json-Content-Type': 'true' } };
      },
      transformResponse: unwrap<ComplaintDetail>('Could not register the complaint'),
      invalidatesTags: [LIST],
    }),
    complaintStep: builder.mutation<ComplaintDetail, ComplaintStepBody>({
      query: ({ id, action, body, ...files }) => {
        const form = new FormData();
        if (action) {
          form.append('action', action);
        }
        if (body) {
          form.append('body', body);
        }
        appendFiles(form, files);
        return {
          url: `/service-complaints/${id}/entries`,
          method: 'POST',
          body: form,
          headers: { 'X-Skip-Json-Content-Type': 'true' },
        };
      },
      transformResponse: unwrap<ComplaintDetail>('Could not save'),
      async onQueryStarted({ id }, { dispatch, queryFulfilled }) {
        try {
          const { data } = await queryFulfilled;
          dispatch(serviceAPI.util.upsertQueryData('getComplaint', id, data));
        } catch {
          // The page shows the error; nothing changed.
        }
      },
      // A refused step (it moved on meanwhile) reloads the complaint, so the page shows where it is now.
      invalidatesTags: (_r, error, { id }) => (error ? [LIST, one(id)] : [LIST]),
    }),
    editComplaint: builder.mutation<ComplaintDetail, EditComplaintBody>({
      query: ({ id, ...body }) => ({ url: `/service-complaints/${id}`, method: 'PUT', body }),
      transformResponse: unwrap<ComplaintDetail>('Could not change the complaint'),
      async onQueryStarted({ id }, { dispatch, queryFulfilled }) {
        try {
          const { data } = await queryFulfilled;
          dispatch(serviceAPI.util.upsertQueryData('getComplaint', id, data));
        } catch {
          // The page shows the error.
        }
      },
      invalidatesTags: [LIST],
    }),
    deleteComplaint: builder.mutation<boolean, number>({
      query: (id) => ({ url: `/service-complaints/${id}`, method: 'DELETE' }),
      transformResponse: unwrap<boolean>('Could not delete the complaint'),
      invalidatesTags: [LIST],
    }),
    /** A saved photo or voice message, as a data: address (the file needs the sign-in). */
    getComplaintFile: builder.query<string, number>({
      query: (id) => ({
        url: `/service-complaints/attachments/${id}`,
        responseHandler: async (response) => {
          if (!response.ok) {
            return response.json().catch(() => null);
          }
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
  useGetComplaintsQuery,
  useGetComplaintQuery,
  useRegisterComplaintMutation,
  useComplaintStepMutation,
  useEditComplaintMutation,
  useDeleteComplaintMutation,
  useGetComplaintFileQuery,
} = serviceAPI;

export const serviceError = (e: unknown, fallback: string): string => {
  const err = e as { data?: { message?: string }; message?: string } | undefined;
  return err?.data?.message || err?.message || fallback;
};
