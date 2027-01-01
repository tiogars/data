import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { McpAdminPage } from './McpAdminPage';
import { McpReviewPage } from './McpReviewPage';

const { approve, reject, refetch } = vi.hoisted(() => ({
  approve: vi.fn(),
  reject: vi.fn(),
  refetch: vi.fn(),
}));

const proposal = { id: 'proposal-1', status: 'PENDING', tool: 'PROPOSE_BRAND', payload: { name: 'Marque test' } };

vi.mock('../../services/mcpApi', () => ({
  useGetMcpStateQuery: () => ({
    currentData: { enabled: true, clients: [{ id: 'client-1', name: 'n8n', enabled: true, tools: ['PROPOSE_BRAND'] }] },
    refetch,
  }),
  useSetMcpStateMutation: () => [],
  useCreateMcpClientMutation: () => [],
  useUpdateMcpClientMutation: () => [],
  useRevokeMcpTokenMutation: () => [],
  useListMcpProposalsQuery: () => ({ currentData: { items: [proposal], totalPages: 1 } }),
  useGetMcpProposalQuery: () => ({ currentData: proposal }),
  useApproveMcpProposalMutation: () => [approve, { isLoading: false }],
  useRejectMcpProposalMutation: () => [reject, { isLoading: false }],
}));

vi.mock('../../services/accessToken', () => ({ getAccessToken: async () => 'admin-session' }));
vi.mock('../../services/runtimeConfig', () => ({ getGatewayBaseUrl: () => 'https://gateway.example' }));

afterEach(() => {
  vi.unstubAllGlobals();
  vi.clearAllMocks();
});

describe('Écrans MCP', () => {
  it('affiche le secret une seule fois et demande le chevauchement explicitement', async () => {
    const user = userEvent.setup();
    const request = vi.fn().mockResolvedValue(Response.json({
      value: 'mcp_test-secret', expiresAt: '2027-04-01T00:00:00Z',
    }));
    vi.stubGlobal('fetch', request);
    render(<McpAdminPage />);

    await user.click(screen.getByRole('button', { name: 'Générer un jeton' }));
    const overlap = screen.getByRole('checkbox', { name: /conserver l’ancien jeton/i });
    expect(overlap).not.toBeChecked();
    await user.click(overlap);
    await user.click(screen.getByRole('button', { name: 'Confirmer' }));
    expect(await screen.findByDisplayValue('mcp_test-secret')).toBeVisible();
    expect(request).toHaveBeenCalledWith('https://gateway.example/mcp-admin/clients/client-1/tokens',
      expect.objectContaining({ method: 'POST', body: '{"keepPrevious":true}', cache: 'no-store' }));

    await user.click(screen.getByRole('button', { name: 'Fermer' }));
    expect(screen.queryByDisplayValue('mcp_test-secret')).not.toBeInTheDocument();
  });

  it('exige un motif avant d’envoyer un refus', async () => {
    const user = userEvent.setup();
    reject.mockReturnValue({ unwrap: async () => ({ ...proposal, status: 'REJECTED' }) });
    render(<McpReviewPage />);
    await user.click(screen.getByRole('button', { name: 'Voir la proposition' }));
    const dialog = within(screen.getByRole('dialog'));
    expect(dialog.getByText('Nom : Marque test')).toBeVisible();
    await user.click(dialog.getByRole('button', { name: 'Refuser' }));
    expect(dialog.getByRole('button', { name: 'Confirmer' })).toBeDisabled();
    await user.type(dialog.getByRole('textbox', { name: /motif du refus/i }), 'Doublon');
    await user.click(dialog.getByRole('button', { name: 'Confirmer' }));
    expect(reject).toHaveBeenCalledWith({ id: 'proposal-1', rejectForm: { reason: 'Doublon' } });
    expect(approve).not.toHaveBeenCalled();
  });
});
