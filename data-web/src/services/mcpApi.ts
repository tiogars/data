import { emptySplitApi as api } from "./emptyApi";
export const addTagTypes = ["mcp-admin", "mcp-review"] as const;
const injectedRtkApi = api
    .enhanceEndpoints({
        addTagTypes,
    })
    .injectEndpoints({
        endpoints: (build) => ({
            setMcpState: build.mutation<
                SetMcpStateApiResponse,
                SetMcpStateApiArg
            >({
                query: (queryArg) => ({
                    url: `/mcp-admin/state`,
                    method: "PUT",
                    body: queryArg.enabledForm,
                }),
                invalidatesTags: ["mcp-admin"],
            }),
            updateMcpClient: build.mutation<
                UpdateMcpClientApiResponse,
                UpdateMcpClientApiArg
            >({
                query: (queryArg) => ({
                    url: `/mcp-admin/clients/${queryArg.clientId}`,
                    method: "PUT",
                    body: queryArg.clientForm,
                }),
                invalidatesTags: ["mcp-admin"],
            }),
            rejectMcpProposal: build.mutation<
                RejectMcpProposalApiResponse,
                RejectMcpProposalApiArg
            >({
                query: (queryArg) => ({
                    url: `/mcp-review/${queryArg.id}/reject`,
                    method: "POST",
                    body: queryArg.rejectForm,
                }),
                invalidatesTags: ["mcp-review"],
            }),
            approveMcpProposal: build.mutation<
                ApproveMcpProposalApiResponse,
                ApproveMcpProposalApiArg
            >({
                query: (queryArg) => ({
                    url: `/mcp-review/${queryArg.id}/approve`,
                    method: "POST",
                }),
                invalidatesTags: ["mcp-review"],
            }),
            createMcpClient: build.mutation<
                CreateMcpClientApiResponse,
                CreateMcpClientApiArg
            >({
                query: (queryArg) => ({
                    url: `/mcp-admin/clients`,
                    method: "POST",
                    body: queryArg.clientForm,
                }),
                invalidatesTags: ["mcp-admin"],
            }),
            rotateMcpToken: build.mutation<
                RotateMcpTokenApiResponse,
                RotateMcpTokenApiArg
            >({
                query: (queryArg) => ({
                    url: `/mcp-admin/clients/${queryArg.clientId}/tokens`,
                    method: "POST",
                    body: queryArg.rotateForm,
                }),
                invalidatesTags: ["mcp-admin"],
            }),
            listMcpProposals: build.query<
                ListMcpProposalsApiResponse,
                ListMcpProposalsApiArg
            >({
                query: (queryArg) => ({
                    url: `/mcp-review`,
                    params: {
                        status: queryArg.status,
                        page: queryArg.page,
                        size: queryArg.size,
                    },
                }),
                providesTags: ["mcp-review"],
            }),
            getMcpProposal: build.query<
                GetMcpProposalApiResponse,
                GetMcpProposalApiArg
            >({
                query: (queryArg) => ({ url: `/mcp-review/${queryArg.id}` }),
                providesTags: ["mcp-review"],
            }),
            getMcpState: build.query<GetMcpStateApiResponse, GetMcpStateApiArg>(
                {
                    query: () => ({ url: `/mcp-admin` }),
                    providesTags: ["mcp-admin"],
                },
            ),
            revokeMcpToken: build.mutation<
                RevokeMcpTokenApiResponse,
                RevokeMcpTokenApiArg
            >({
                query: (queryArg) => ({
                    url: `/mcp-admin/clients/${queryArg.clientId}/tokens/${queryArg.tokenId}`,
                    method: "DELETE",
                }),
                invalidatesTags: ["mcp-admin"],
            }),
        }),
        overrideExisting: false,
    });
export { injectedRtkApi as mcpApi };
export type SetMcpStateApiResponse = unknown;
export type SetMcpStateApiArg = {
    enabledForm: EnabledForm;
};
export type UpdateMcpClientApiResponse = /** status 200 OK */ ClientView;
export type UpdateMcpClientApiArg = {
    clientId: string;
    clientForm: ClientForm;
};
export type RejectMcpProposalApiResponse = /** status 200 OK */ ProposalView;
export type RejectMcpProposalApiArg = {
    id: string;
    rejectForm: RejectForm;
};
export type ApproveMcpProposalApiResponse = /** status 200 OK */ ProposalView;
export type ApproveMcpProposalApiArg = {
    id: string;
};
export type CreateMcpClientApiResponse = /** status 200 OK */ ClientView;
export type CreateMcpClientApiArg = {
    clientForm: ClientForm;
};
export type RotateMcpTokenApiResponse = /** status 200 OK */ IssuedToken;
export type RotateMcpTokenApiArg = {
    clientId: string;
    rotateForm: RotateForm;
};
export type ListMcpProposalsApiResponse = /** status 200 OK */ ProposalPage;
export type ListMcpProposalsApiArg = {
    status?: "PENDING" | "APPROVED" | "REJECTED";
    page?: number;
    size?: number;
};
export type GetMcpProposalApiResponse = /** status 200 OK */ ProposalView;
export type GetMcpProposalApiArg = {
    id: string;
};
export type GetMcpStateApiResponse = /** status 200 OK */ State;
export type GetMcpStateApiArg = void;
export type RevokeMcpTokenApiResponse = unknown;
export type RevokeMcpTokenApiArg = {
    clientId: string;
    tokenId: string;
};
export type EnabledForm = {
    enabled?: boolean;
};
export type TokenView = {
    id?: string;
    expiresAt?: string;
    graceUntil?: string;
};
export type ClientView = {
    id?: string;
    name?: string;
    enabled?: boolean;
    tools?: ("PROPOSE_GTIN" | "PROPOSE_BRICK" | "PROPOSE_BRAND")[];
    tokens?: TokenView[];
};
export type ClientForm = {
    /** Nom unique du client. */
    name: string;
    /** Autoriser les jetons de ce client. */
    enabled: boolean;
    /** Liste des outils autorises ; vide par defaut. */
    tools: ("PROPOSE_GTIN" | "PROPOSE_BRICK" | "PROPOSE_BRAND")[];
};
export type Payload = {
    code?: string;
    number?: string;
    title?: string;
    name?: string;
    description?: string;
    tags?: string[];
};
export type ProposalView = {
    id?: string;
    clientId?: string;
    tool?: "PROPOSE_GTIN" | "PROPOSE_BRICK" | "PROPOSE_BRAND";
    payload?: Payload;
    status?: "PENDING" | "APPROVED" | "REJECTED";
    createdAt?: string;
    decidedAt?: string;
    decidedBy?: string;
    reason?: string;
    recordId?: string;
};
export type RejectForm = {
    reason?: string;
};
export type IssuedToken = {
    value?: string;
    expiresAt?: string;
};
export type RotateForm = {
    keepPrevious?: boolean;
};
export type ProposalPage = {
    items?: ProposalView[];
    total?: number;
    totalPages?: number;
};
export type State = {
    enabled?: boolean;
    clients?: ClientView[];
};
export const {
    useSetMcpStateMutation,
    useUpdateMcpClientMutation,
    useRejectMcpProposalMutation,
    useApproveMcpProposalMutation,
    useCreateMcpClientMutation,
    useRotateMcpTokenMutation,
    useListMcpProposalsQuery,
    useGetMcpProposalQuery,
    useGetMcpStateQuery,
    useRevokeMcpTokenMutation,
} = injectedRtkApi;
