import { useState, type FC, type FormEvent } from 'react';
import {
  Alert, Box, Button, Checkbox, Dialog, DialogActions, DialogContent, DialogTitle,
  FormControlLabel, Paper, Stack, Switch, TextField, Typography,
} from '@mui/material';
import {
  useCreateMcpClientMutation, useGetMcpStateQuery, useRevokeMcpTokenMutation,
  useSetMcpStateMutation, useUpdateMcpClientMutation,
  type ClientView, type IssuedToken, type RotateForm,
} from '../../services/mcpApi';
import { getAccessToken } from '../../services/accessToken';
import { getGatewayBaseUrl } from '../../services/runtimeConfig';
import { formatMcpDate, mcpError, mcpTools, type McpTool } from './mcpDisplay';

type Editor = { id?: string; name: string; enabled: boolean; tools: McpTool[] };
type Confirmation =
  | { kind: 'disable' }
  | { kind: 'revoke'; clientId: string; tokenId: string }
  | { kind: 'rotate'; clientId: string; keepPrevious: boolean };

async function issueOneTimeToken(clientId: string, form: RotateForm): Promise<IssuedToken> {
  const accessToken = await getAccessToken();
  if (!accessToken) throw new Error('Veuillez vous reconnecter.');
  // Le secret affiché une seule fois ne doit pas entrer dans le cache ni les actions Redux.
  const base = getGatewayBaseUrl().replace(/\/+$/, '');
  const response = await fetch(`${base}/mcp-admin/clients/${encodeURIComponent(clientId)}/tokens`, {
    method: 'POST',
    headers: { Authorization: `Bearer ${accessToken}`, 'Content-Type': 'application/json' },
    cache: 'no-store',
    body: JSON.stringify(form),
  });
  if (!response.ok) throw new Error(mcpError({ status: response.status }));
  const token: IssuedToken = await response.json();
  if (typeof token.value !== 'string' || !token.value) throw new Error("Le jeton n'a pas été renvoyé.");
  return token;
}

export const McpAdminPage: FC = () => {
  const state = useGetMcpStateQuery();
  const [setState] = useSetMcpStateMutation();
  const [createClient] = useCreateMcpClientMutation();
  const [updateClient] = useUpdateMcpClientMutation();
  const [revoke] = useRevokeMcpTokenMutation();
  const [editor, setEditor] = useState<Editor | null>(null);
  const [confirmation, setConfirmation] = useState<Confirmation | null>(null);
  const [issued, setIssued] = useState<IssuedToken | null>(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const run = async (action: () => Promise<void>) => {
    setError(null);
    setBusy(true);
    try {
      await action();
    } catch (failure) {
      setError(mcpError(failure));
    } finally {
      setBusy(false);
    }
  };

  const edit = (client?: ClientView) => {
    setError(null);
    setEditor({ id: client?.id, name: client?.name ?? '', enabled: client?.enabled ?? false, tools: client?.tools ?? [] });
  };

  const save = (event: FormEvent) => {
    event.preventDefault();
    if (!editor?.name.trim()) return;
    const { id, ...clientForm } = editor;
    void run(async () => {
      if (id) await updateClient({ clientId: id, clientForm }).unwrap();
      else await createClient({ clientForm }).unwrap();
      setEditor(null);
    });
  };

  const confirm = () => {
    if (!confirmation) return;
    void run(async () => {
      if (confirmation.kind === 'disable') await setState({ enabledForm: { enabled: false } }).unwrap();
      if (confirmation.kind === 'revoke') await revoke(confirmation).unwrap();
      if (confirmation.kind === 'rotate') {
        const token = await issueOneTimeToken(confirmation.clientId, { keepPrevious: confirmation.keepPrevious });
        setIssued(token);
        void state.refetch();
      }
      setConfirmation(null);
    });
  };

  const ask = (decision: Confirmation) => {
    setError(null);
    setConfirmation(decision);
  };

  return (
    <Stack spacing={2} sx={{ p: { xs: 2, md: 3 } }}>
      <Typography component="h1" variant="h4">Paramétrage MCP</Typography>
      {state.isLoading && <Alert severity="info">Chargement du paramétrage…</Alert>}
      {state.isError && <Alert severity="error">{mcpError(state.error)}</Alert>}
      {error && !editor && !confirmation && <Alert severity="error">{error}</Alert>}
      {state.currentData && !state.isError && <>
        <FormControlLabel label="Activer le serveur MCP" control={<Switch
          checked={state.currentData.enabled === true}
          disabled={busy}
          onChange={(_, enabled) => {
            if (enabled) void run(async () => { await setState({ enabledForm: { enabled } }).unwrap(); });
            else ask({ kind: 'disable' });
          }}
        />} />
        <Button variant="contained" sx={{ alignSelf: 'flex-start', minHeight: 48 }} onClick={() => edit()} disabled={busy}>
          Ajouter un client
        </Button>
        {(state.currentData.clients ?? []).map((client) => {
          const clientId = client.id;
          if (!clientId) return null;
          return (
            <Paper key={clientId} variant="outlined" sx={{ p: 2 }}>
              <Stack spacing={1}>
                <Typography component="h2" variant="h6">{client.name} — {client.enabled ? 'actif' : 'désactivé'}</Typography>
                <Typography>{mcpTools.filter(({ value }) => client.tools?.includes(value)).map(({ label }) => label)
                  .join(', ') || 'Aucun domaine autorisé'}</Typography>
                <Stack spacing={1} direction={{ xs: 'column', sm: 'row' }}>
                  <Button sx={{ minHeight: 48 }} onClick={() => edit(client)} disabled={busy}>Modifier</Button>
                  <Button sx={{ minHeight: 48 }} disabled={busy}
                    onClick={() => ask({ kind: 'rotate', clientId, keepPrevious: false })}>Générer un jeton</Button>
                </Stack>
                {!client.tokens?.length && <Typography color="text.secondary">Aucun jeton utilisable.</Typography>}
                {client.tokens?.map((token) => {
                  const tokenId = token.id;
                  if (!tokenId) return null;
                  return (
                    <Stack key={tokenId} direction={{ xs: 'column', sm: 'row' }} sx={{ alignItems: { sm: 'center' } }} spacing={1}>
                      <Typography>{token.graceUntil
                        ? `Ancien jeton — utilisable jusqu’au ${formatMcpDate(token.graceUntil)}`
                        : `Jeton actif — expire le ${formatMcpDate(token.expiresAt)}`}</Typography>
                      <Button color="error" sx={{ minHeight: 48 }} disabled={busy}
                        onClick={() => ask({ kind: 'revoke', clientId, tokenId })}>Révoquer</Button>
                    </Stack>
                  );
                })}
              </Stack>
            </Paper>
          );
        })}
      </>}
      <Dialog open={editor !== null} onClose={() => !busy && setEditor(null)} fullWidth maxWidth="sm">
        {editor && <Box component="form" onSubmit={save}>
          <DialogTitle>{editor.id ? 'Modifier le client' : 'Ajouter un client'}</DialogTitle>
          <DialogContent>
            <Stack spacing={1} sx={{ pt: 1 }}>
              {error && <Alert severity="error">{error}</Alert>}
              <TextField label="Nom du client" required value={editor.name} disabled={busy} fullWidth
                slotProps={{ htmlInput: { maxLength: 100 } }}
                onChange={(event) => setEditor({ ...editor, name: event.target.value })} />
              <FormControlLabel label="Client actif" control={<Switch checked={editor.enabled} disabled={busy}
                onChange={(_, enabled) => setEditor({ ...editor, enabled })} />} />
              <Alert severity="warning">
                Chaque domaine sélectionné autorise la lecture, la recherche, la création, la modification et la
                suppression définitive, sans validation humaine.
              </Alert>
              {mcpTools.map(({ value, label }) => <FormControlLabel key={value} label={label}
                control={<Checkbox checked={editor.tools.includes(value)} disabled={busy}
                  onChange={(_, selected) => setEditor({
                    ...editor, tools: selected ? [...editor.tools, value] : editor.tools.filter((tool) => tool !== value),
                  })} />} />)}
            </Stack>
          </DialogContent>
          <DialogActions>
            <Button disabled={busy} onClick={() => setEditor(null)}>Annuler</Button>
            <Button disabled={busy || !editor.name.trim()} type="submit" variant="contained">Enregistrer</Button>
          </DialogActions>
        </Box>}
      </Dialog>
      <Dialog open={confirmation !== null} onClose={() => !busy && setConfirmation(null)} fullWidth maxWidth="sm">
        <DialogTitle>{confirmation?.kind === 'rotate' ? 'Générer un jeton' : 'Confirmer la désactivation'}</DialogTitle>
        <DialogContent>
          {error && <Alert severity="error">{error}</Alert>}
          {confirmation?.kind === 'rotate' ? <>
            <Typography>Le jeton sera affiché une seule fois. Copiez-le dans les identifiants n8n.</Typography>
            <FormControlLabel label="Conserver l’ancien jeton pendant 15 minutes"
              control={<Checkbox checked={confirmation.keepPrevious} disabled={busy}
                onChange={(_, keepPrevious) => setConfirmation({ ...confirmation, keepPrevious })} />} />
          </> : <Typography>
            {confirmation?.kind === 'disable' ? 'Les agents ne pourront plus lire ni modifier de données via MCP.'
              : 'Ce jeton cessera immédiatement de fonctionner.'}
          </Typography>}
        </DialogContent>
        <DialogActions>
          <Button disabled={busy} onClick={() => setConfirmation(null)}>Annuler</Button>
          <Button disabled={busy} variant="contained" onClick={confirm}>Confirmer</Button>
        </DialogActions>
      </Dialog>
      <Dialog open={issued !== null} onClose={() => setIssued(null)} fullWidth maxWidth="sm">
        <DialogTitle>Jeton d’accès MCP</DialogTitle>
        <DialogContent>
          <Stack spacing={2}>
            <Alert severity="warning">Copiez ce jeton maintenant. Il ne sera plus affiché après fermeture.</Alert>
            <TextField label="Jeton Bearer" value={issued?.value ?? ''} fullWidth
              slotProps={{ input: { readOnly: true } }} onFocus={(event) => event.target.select()} />
            <Typography>Expire le {formatMcpDate(issued?.expiresAt)}</Typography>
          </Stack>
        </DialogContent>
        <DialogActions><Button onClick={() => setIssued(null)}>Fermer</Button></DialogActions>
      </Dialog>
    </Stack>
  );
};
