/**
 * Customers API - RTK Query endpoints for Customer module
 */

import { baseApi } from '../../app/baseApi';
import { API_ENDPOINTS } from '../../services/endpoints';
import type { ApiResponse, PaginatedApiResponse } from '../../types/api.types';
import type {
  Customer,
  CustomerCreate,
  CustomerListParams,
  CustomerRequirements,
  CustomerRequirementsCreate,
  CustomerRequirementsUpdate,
  CustomerStatistics,
  CustomerUpdate,
  PipelineDto,
  WorkflowHistoryDto,
  ProjectTypeFilter,
} from './types';

/** A quotation that follows its customer's stage, as the status window names it. */
export interface QuotationEffectRow {
  id: number;
  quotationNumber?: string | null;
  projectName?: string | null;
  versionNumber?: number | null;
  status?: string | null;
}

export interface QuotationEffects {
  /** Confirmed approves one completed quotation; Lost cancels every open one. */
  action: 'APPROVE' | 'CANCEL' | 'TAKE_BACK' | null;
  /** Newest first. */
  quotations: QuotationEffectRow[];
}

export const customersAPI = baseApi.injectEndpoints({
  endpoints: (builder) => ({
    // List customers (paginated, filtered)
    getCustomers: builder.query<Customer[], CustomerListParams | void>({
      query: (params) => ({
        url: API_ENDPOINTS.CUSTOMERS.BASE,
        params: params || {},
      }),
      transformResponse: (response: PaginatedApiResponse<Customer>) =>
        response.data?.content ?? [],
      providesTags: (result) =>
        result
          ? [
              ...result.map((c) => ({ type: 'Customers' as const, id: c.id })),
              { type: 'Customers', id: 'LIST' },
            ]
          : [{ type: 'Customers', id: 'LIST' }],
    }),

    // Get paginated response meta if needed
    getCustomersPage: builder.query<PaginatedApiResponse<Customer>['data'], CustomerListParams | void>({
      query: (params) => ({
        url: API_ENDPOINTS.CUSTOMERS.BASE,
        params: params || {},
      }),
      transformResponse: (response: PaginatedApiResponse<Customer>) => response.data,
      providesTags: [{ type: 'Customers', id: 'PAGE' }],
    }),

    // Get customer by ID
    getCustomerById: builder.query<Customer, number>({
      query: (id) => API_ENDPOINTS.CUSTOMERS.BY_ID(id),
      transformResponse: (response: ApiResponse<Customer>) => response.data as Customer,
      providesTags: (result, error, id) => [{ type: 'Customers', id }],
    }),

    // Create customer
    createCustomer: builder.mutation<Customer, CustomerCreate>({
      query: (body) => ({
        url: API_ENDPOINTS.CUSTOMERS.BASE,
        method: 'POST',
        body,
      }),
      transformResponse: (response: ApiResponse<Customer>) => response.data as Customer,
      invalidatesTags: [
        { type: 'Customers', id: 'LIST' },
        { type: 'Customers', id: 'PAGE' },
        { type: 'Customers', id: 'STATS' },
      ],
    }),

    // Update customer
    updateCustomer: builder.mutation<Customer, CustomerUpdate>({
      query: ({ id, ...rest }) => ({
        url: API_ENDPOINTS.CUSTOMERS.BY_ID(id),
        method: 'PUT',
        body: { id, ...rest },
      }),
      transformResponse: (response: ApiResponse<Customer>) => response.data as Customer,
      // Optimistic update for getCustomerById
      async onQueryStarted({ id, ...patch }, { dispatch, queryFulfilled }) {
        const patchResult = dispatch(
          customersAPI.util.updateQueryData('getCustomerById', id, (draft) => {
            Object.assign(draft, patch);
          })
        );
        try {
          await queryFulfilled;
        } catch {
          patchResult.undo();
        }
      },
      invalidatesTags: (result, error, arg) => [
        { type: 'Customers', id: arg.id },
        { type: 'Customers', id: 'LIST' },
        { type: 'Customers', id: 'PAGE' },
        // updateCustomer writes a "Customer Update" workflow-history row. The activity feed now
        // sits on Overview next to the Edit button, so without this the user saves an edit and
        // watches the feed not mention it.
        { type: 'Customers', id: `WORKFLOW-${arg.id}` },
      ],
    }),

    // Delete customer
    deleteCustomer: builder.mutation<ApiResponse<string>, number>({
      query: (id) => ({
        url: API_ENDPOINTS.CUSTOMERS.BY_ID(id),
        method: 'DELETE',
      }),
      // Optimistically remove from list
      async onQueryStarted(id, { dispatch, queryFulfilled }) {
        const patchList = dispatch(
          customersAPI.util.updateQueryData('getCustomers', undefined, (draft) => {
            return draft.filter((c) => c.id !== id);
          })
        );
        const patchPage = dispatch(
          customersAPI.util.updateQueryData('getCustomersPage', undefined, (draft) => {
            if (!draft) return;
            // Adjust page content and total counts defensively
            draft.content = draft.content?.filter((c) => c.id !== id) ?? [];
            if (typeof draft.totalElements === 'number' && draft.totalElements > 0) {
              draft.totalElements = draft.totalElements - 1;
            }
          })
        );
        try {
          await queryFulfilled;
        } catch {
          patchList.undo();
          patchPage.undo();
        }
      },
      invalidatesTags: [
        { type: 'Customers', id: 'LIST' },
        { type: 'Customers', id: 'PAGE' },
        { type: 'Customers', id: 'STATS' },
      ],
    }),

    // Update status
    updateCustomerStatus: builder.mutation<
      ApiResponse<string>,
      {
        id: number;
        status: string;
        reason?: string;
        /** Required by the server when moving to DESIGN_STAGE (unless a designer is already assigned). */
        designerId?: number;
        designDueDate?: string;
        designPriority?: string;
        /** A customer with Kitchen and Wardrobe: the wardrobe design's designer (the fields above are the kitchen's). */
        wardrobeDesignerId?: number;
        wardrobeDesignDueDate?: string;
        wardrobeDesignPriority?: string;
        /** Moving to CONFIRMED: which completed quotation is approved (the newest when left out). */
        approveQuotationId?: number;
      }
    >(
      {
        query: ({
          id,
          status,
          reason,
          designerId,
          designDueDate,
          designPriority,
          wardrobeDesignerId,
          wardrobeDesignDueDate,
          wardrobeDesignPriority,
          approveQuotationId,
        }) => ({
          url: API_ENDPOINTS.CUSTOMERS.STATUS(id),
          method: 'PATCH',
          params: {
            status,
            reason,
            ...(designerId ? { designerId } : {}),
            ...(designDueDate ? { designDueDate } : {}),
            ...(designPriority ? { designPriority } : {}),
            ...(wardrobeDesignerId ? { wardrobeDesignerId } : {}),
            ...(wardrobeDesignDueDate ? { wardrobeDesignDueDate } : {}),
            ...(wardrobeDesignPriority ? { wardrobeDesignPriority } : {}),
            ...(approveQuotationId ? { approveQuotationId } : {}),
          },
        }),
        // The endpoint answers 200 with success:false when it refuses (e.g. "Choose a designer"),
        // so treat that as an error: the caller shows the message and the optimistic status is undone.
        transformResponse: (response: ApiResponse<string>) => {
          if (response && response.success === false) {
            throw new Error(response.message || 'Failed to update status');
          }
          return response;
        },
        // Optimistic update
        async onQueryStarted({ id, status }, { dispatch, queryFulfilled }) {
          const patchResult = dispatch(
            customersAPI.util.updateQueryData('getCustomerById', id, (draft) => {
              if (draft) draft.status = status as Customer['status'];
            })
          );
          try {
            await queryFulfilled;
          } catch {
            patchResult.undo();
          }
        },
        invalidatesTags: (r, e, { id }) => [
          { type: 'Customers', id },
          { type: 'Customers', id: 'LIST' },
          { type: 'Customers', id: 'PAGE' },
          { type: 'Customers', id: 'STATS' },
          // A status change writes a workflow-history row; without this the activity feed
          // would keep serving the pre-change list from cache.
          { type: 'Customers', id: `WORKFLOW-${id}` },
          // Moving to Design assigns a designer (queues, workload, bells).
          'Designs',
          // Confirmed approves a completed quotation, Lost cancels the open ones.
          'Quotations',
          'QuotationWork',
          'QuotationEditRequests',
        ],
      }
    ),

    // Star or unstar a customer (shared by the whole team; starred ones stay at the top).
    toggleCustomerHighlight: builder.mutation<Customer, { id: number; highlighted: boolean }>({
      query: ({ id, highlighted }) => ({
        url: `${API_ENDPOINTS.CUSTOMERS.BY_ID(id)}/highlight`,
        method: 'PATCH',
        body: { highlighted },
      }),
      transformResponse: (response: ApiResponse<Customer>) => {
        if (response && response.success === false) {
          throw new Error(response.message || 'Failed to change the star');
        }
        return response.data as Customer;
      },
      invalidatesTags: (r, e, { id }) => [
        { type: 'Customers', id },
        { type: 'Customers', id: 'LIST' },
        { type: 'Customers', id: 'PAGE' },
      ],
    }),

    // What moving this customer to a stage would do to their quotations (no amounts).
    getQuotationEffects: builder.query<QuotationEffects, { customerId: number; status: string }>({
      query: ({ customerId, status }) => ({
        url: `${API_ENDPOINTS.CUSTOMERS.BY_ID(customerId)}/quotation-effects`,
        params: { status },
      }),
      transformResponse: (response: ApiResponse<QuotationEffects>) =>
        response.data ?? { action: null, quotations: [] },
      providesTags: ['Quotations'],
    }),

    // Statistics
    // Counts per stage; with a project-type filter word, only the customers it matches.
    getCustomerStatistics: builder.query<CustomerStatistics, ProjectTypeFilter | void>({
      query: (projectType) => ({
        url: API_ENDPOINTS.CUSTOMERS.STATISTICS,
        params: projectType ? { projectType } : {},
      }),
      transformResponse: (response: ApiResponse<CustomerStatistics>) => response.data as CustomerStatistics,
      providesTags: [{ type: 'Customers', id: 'STATS' }],
    }),

    // Pipeline
    getPipeline: builder.query<PipelineDto, number>({
      query: (customerId) => API_ENDPOINTS.CUSTOMERS.PIPELINE(customerId),
      transformResponse: (response: ApiResponse<PipelineDto>) => response.data as PipelineDto,
      providesTags: (r, e, customerId) => [{ type: 'Customers', id: `PIPELINE-${customerId}` }],
    }),

    updatePipeline: builder.mutation<PipelineDto, { customerId: number; pipeline: PipelineDto }>({
      query: ({ customerId, pipeline }) => ({
        url: API_ENDPOINTS.CUSTOMERS.PIPELINE(customerId),
        method: 'PUT',
        body: pipeline,
      }),
      transformResponse: (response: ApiResponse<PipelineDto>) => response.data as PipelineDto,
      async onQueryStarted({ customerId, pipeline }, { dispatch, queryFulfilled }) {
        const patchResult = dispatch(
          customersAPI.util.updateQueryData('getPipeline', customerId, (draft) => {
            Object.assign(draft, pipeline);
          })
        );
        try {
          await queryFulfilled;
        } catch {
          patchResult.undo();
        }
      },
      invalidatesTags: (r, e, { customerId }) => [
        { type: 'Customers', id: `PIPELINE-${customerId}` },
        { type: 'Customers', id: 'LIST' },
      ],
    }),

    // Workflow history by customer
    getWorkflowHistoryByCustomer: builder.query<WorkflowHistoryDto[], number>({
      query: (customerId) => `/workflow/customer/${customerId}`,
      transformResponse: (response: ApiResponse<WorkflowHistoryDto[]>) =>
        (response.data as WorkflowHistoryDto[]) ?? [],
      providesTags: (r, e, customerId) => [{ type: 'Customers', id: `WORKFLOW-${customerId}` }],
    }),

    // A free-text note pinned to the customer's activity feed.
    addCustomerNote: builder.mutation<WorkflowHistoryDto, { customerId: number; note: string }>({
      query: ({ customerId, note }) => ({
        url: `/workflow/customer/${customerId}/notes`,
        method: 'POST',
        body: { note },
      }),
      transformResponse: (response: ApiResponse<WorkflowHistoryDto>) => response.data as WorkflowHistoryDto,
      invalidatesTags: (r, e, { customerId }) => [{ type: 'Customers', id: `WORKFLOW-${customerId}` }],
    }),

    // Customer Requirements
    getCustomerRequirements: builder.query<CustomerRequirements, number>({
      query: (customerId) => API_ENDPOINTS.CUSTOMERS.REQUIREMENTS(customerId),
      transformResponse: (response: ApiResponse<CustomerRequirements>) => response.data as CustomerRequirements,
      providesTags: (result, error, customerId) => [{ type: 'Customers', id: `REQUIREMENTS-${customerId}` }],
    }),

    createCustomerRequirements: builder.mutation<CustomerRequirements, { customerId: number; data: CustomerRequirementsCreate }>({
      query: ({ customerId, data }) => ({
        url: API_ENDPOINTS.CUSTOMERS.REQUIREMENTS(customerId),
        method: 'POST',
        body: data,
      }),
      transformResponse: (response: ApiResponse<CustomerRequirements>) => response.data as CustomerRequirements,
      invalidatesTags: (result, error, { customerId }) => [
        { type: 'Customers', id: `REQUIREMENTS-${customerId}` },
      ],
    }),

    updateCustomerRequirements: builder.mutation<CustomerRequirements, { customerId: number; data: CustomerRequirementsUpdate }>({
      query: ({ customerId, data }) => ({
        url: API_ENDPOINTS.CUSTOMERS.REQUIREMENTS(customerId),
        method: 'PUT',
        body: data,
      }),
      transformResponse: (response: ApiResponse<CustomerRequirements>) => response.data as CustomerRequirements,
      invalidatesTags: (result, error, { customerId }) => [
        { type: 'Customers', id: `REQUIREMENTS-${customerId}` },
      ],
    }),

    deleteCustomerRequirements: builder.mutation<ApiResponse<string>, number>({
      query: (customerId) => ({
        url: API_ENDPOINTS.CUSTOMERS.REQUIREMENTS(customerId),
        method: 'DELETE',
      }),
      invalidatesTags: (result, error, customerId) => [
        { type: 'Customers', id: `REQUIREMENTS-${customerId}` },
      ],
    }),
  }),
  overrideExisting: false,
});

export const {
  useGetCustomersQuery,
  useGetCustomersPageQuery,
  useGetCustomerByIdQuery,
  useCreateCustomerMutation,
  useUpdateCustomerMutation,
  useDeleteCustomerMutation,
  useUpdateCustomerStatusMutation,
  useGetQuotationEffectsQuery,
  useToggleCustomerHighlightMutation,
  useGetCustomerStatisticsQuery,
  useGetPipelineQuery,
  useUpdatePipelineMutation,
  useGetWorkflowHistoryByCustomerQuery,
  useAddCustomerNoteMutation,
  useGetCustomerRequirementsQuery,
  useCreateCustomerRequirementsMutation,
  useUpdateCustomerRequirementsMutation,
  useDeleteCustomerRequirementsMutation,
} = customersAPI;

export default customersAPI;


