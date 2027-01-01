import { emptySplitApi as api } from "./emptyApi";
export const addTagTypes = ["mcp-admin"] as const;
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
export type CreateMcpClientApiResponse = /** status 200 OK */ ClientView;
export type CreateMcpClientApiArg = {
    clientForm: ClientForm;
};
export type RotateMcpTokenApiResponse = /** status 200 OK */ IssuedToken;
export type RotateMcpTokenApiArg = {
    clientId: string;
    rotateForm: RotateForm;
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
    tools?: ("GTIN" | "BRICK" | "BRAND")[];
    tokens?: TokenView[];
};
export type ClientForm = {
    /** Nom unique du client. */
    name: string;
    /** Autoriser les jetons de ce client. */
    enabled: boolean;
    /** Domaines autorises pour le CRUD et la recherche ; vide par defaut. */
    tools: ("GTIN" | "BRICK" | "BRAND")[];
};
export type IssuedToken = {
    value?: string;
    expiresAt?: string;
};
export type RotateForm = {
    keepPrevious?: boolean;
};
export type State = {
    enabled?: boolean;
    clients?: ClientView[];
};
export const {
    useSetMcpStateMutation,
    useUpdateMcpClientMutation,
    useCreateMcpClientMutation,
    useRotateMcpTokenMutation,
    useGetMcpStateQuery,
    useRevokeMcpTokenMutation,
} = injectedRtkApi;
