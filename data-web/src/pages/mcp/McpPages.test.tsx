import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { McpAdminPage } from './McpAdminPage';

const { update, refetch } = vi.hoisted(() => ({
  update: vi.fn(),
  refetch: vi.fn(),
}));

vi.mock('../../services/mcpApi', () => ({
  useGetMcpStateQuery: () => ({
    currentData: { enabled: true, clients: [{ id: 'client-1', name: 'n8n', enabled: true, tools: ['BRAND'] }] },
    refetch,
  }),
  useSetMcpStateMutation: () => [],
  useCreateMcpClientMutation: () => [],
  useUpdateMcpClientMutation: () => [update],
  useRevokeMcpTokenMutation: () => [],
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

  it('affiche le droit de suppression avant d’enregistrer les domaines autorisés', async () => {
    const user = userEvent.setup();
    update.mockReturnValue({ unwrap: async () => ({}) });
    render(<McpAdminPage />);
    await user.click(screen.getByRole('button', { name: 'Modifier' }));
    expect(screen.getByRole('alert')).toHaveTextContent('suppression définitive, sans validation humaine');
    expect(screen.getByRole('checkbox', { name: 'Marques' })).toBeChecked();
    await user.click(screen.getByRole('checkbox', { name: 'GTIN' }));
    await user.click(screen.getByRole('button', { name: 'Enregistrer' }));
    expect(update).toHaveBeenCalledWith({ clientId: 'client-1', clientForm: {
      name: 'n8n', enabled: true, tools: ['BRAND', 'GTIN'],
    } });
  });
});
