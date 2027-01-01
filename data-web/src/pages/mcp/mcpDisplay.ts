import type { ClientForm } from '../../services/mcpApi';

export type McpTool = NonNullable<ClientForm['tools']>[number];

export const mcpTools: { value: McpTool; label: string }[] = [
  { value: 'PROPOSE_GTIN', label: 'Proposer un GTIN' },
  { value: 'PROPOSE_BRICK', label: 'Proposer une brique' },
  { value: 'PROPOSE_BRAND', label: 'Proposer une marque' },
];

export function formatMcpDate(value: string | undefined) {
  return value ? new Date(value).toLocaleString('fr-FR') : '—';
}

export function mcpError(error: unknown) {
  if (error instanceof Error) return error.message;
  if (typeof error === 'object' && error !== null) {
    if ('status' in error && (error.status === 401 || error.status === 403)) {
      return "Votre compte n'a pas accès à cet écran ou votre session a expiré.";
    }
    if ('data' in error && typeof error.data === 'string' && error.data.trim()) return error.data;
    if ('data' in error && typeof error.data === 'object' && error.data !== null
      && 'detail' in error.data && typeof error.data.detail === 'string') return error.data.detail;
  }
  return "L'opération MCP a échoué. Réessayez ou contactez un administrateur.";
}
