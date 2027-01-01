import { useState, type FC } from 'react';
import {
  Alert, Button, Dialog, DialogActions, DialogContent, DialogTitle, MenuItem, Pagination,
  Paper, Stack, Table, TableBody, TableCell, TableContainer, TableHead, TableRow,
  TextField, Typography, useMediaQuery, useTheme,
} from '@mui/material';
import {
  useApproveMcpProposalMutation, useGetMcpProposalQuery, useListMcpProposalsQuery,
  useRejectMcpProposalMutation, type ProposalView,
} from '../../services/mcpApi';
import { formatMcpDate, mcpError, mcpTools } from './mcpDisplay';

type Status = NonNullable<ProposalView['status']>;
const statusLabels: Record<Status, string> = { PENDING: 'En attente', APPROVED: 'Approuvées', REJECTED: 'Refusées' };

const proposalTitle = (proposal: ProposalView) => {
  const payload = proposal.payload;
  return payload?.name ?? payload?.title ?? payload?.code ?? proposal.id;
};

export const McpReviewPage: FC = () => {
  const desktop = useMediaQuery(useTheme().breakpoints.up('md'));
  const [status, setStatus] = useState<Status>('PENDING');
  const [page, setPage] = useState(0);
  const [selectedId, setSelectedId] = useState('');
  const [decision, setDecision] = useState<'approve' | 'reject' | null>(null);
  const [reason, setReason] = useState('');
  const [error, setError] = useState<string | null>(null);
  const proposals = useListMcpProposalsQuery({ status, page, size: 20 });
  const selected = useGetMcpProposalQuery({ id: selectedId }, { skip: !selectedId });
  const [approve, approval] = useApproveMcpProposalMutation();
  const [reject, rejection] = useRejectMcpProposalMutation();
  const busy = approval.isLoading || rejection.isLoading;
  const detail = selected.currentData;
  const totalPages = proposals.currentData?.totalPages ?? 0;
  const rows = proposals.isError ? [] : proposals.currentData?.items ?? [];
  const toolLabel = (proposal: ProposalView) => mcpTools.find(({ value }) => value === proposal.tool)?.label;
  const viewButton = (proposal: ProposalView) => (
    <Button sx={{ minHeight: 48 }} disabled={!proposal.id}
      onClick={() => setSelectedId(proposal.id ?? '')}>Voir la proposition</Button>
  );

  const close = () => {
    setSelectedId('');
    setDecision(null);
    setReason('');
    setError(null);
  };

  const confirm = async () => {
    setError(null);
    try {
      if (decision === 'approve') await approve({ id: selectedId }).unwrap();
      else if (decision === 'reject') await reject({ id: selectedId, rejectForm: { reason: reason.trim() } }).unwrap();
      close();
      // Une décision peut retirer le dernier résultat de la page en cours.
      if (page > 0 && proposals.currentData?.items?.length === 1) setPage(page - 1);
    } catch (failure) {
      setError(mcpError(failure));
    }
  };

  return (
    <Stack spacing={2} sx={{ p: { xs: 2, md: 3 } }}>
      <Typography component="h1" variant="h4">Validation des propositions MCP</Typography>
      <TextField select label="Statut" value={status} sx={{ maxWidth: 360 }}
        onChange={(event) => {
          const next = event.target.value;
          if (next === 'PENDING' || next === 'APPROVED' || next === 'REJECTED') {
            setStatus(next);
            setPage(0);
          }
        }}>
        {Object.entries(statusLabels).map(([value, label]) => <MenuItem key={value} value={value}>{label}</MenuItem>)}
      </TextField>
      {proposals.isFetching && <Alert severity="info">Chargement des propositions…</Alert>}
      {proposals.isError && <Alert severity="error">{mcpError(proposals.error)}</Alert>}
      {!proposals.isFetching && !proposals.isError && proposals.currentData?.items?.length === 0 &&
        <Alert severity="info">Aucune proposition à afficher.</Alert>}
      {desktop && rows.length > 0 && <TableContainer component={Paper} variant="outlined">
        <Table aria-label="Propositions MCP">
          <TableHead><TableRow>
            <TableCell>Proposition</TableCell>
            <TableCell>Outil</TableCell>
            <TableCell>Soumise le</TableCell>
            <TableCell align="right">Action</TableCell>
          </TableRow></TableHead>
          <TableBody>{rows.map((proposal) => (
            <TableRow key={proposal.id}>
              <TableCell component="th" scope="row" sx={{ overflowWrap: 'anywhere' }}>{proposalTitle(proposal)}</TableCell>
              <TableCell>{toolLabel(proposal)}</TableCell>
              <TableCell>{formatMcpDate(proposal.createdAt)}</TableCell>
              <TableCell align="right">{viewButton(proposal)}</TableCell>
            </TableRow>
          ))}</TableBody>
        </Table>
      </TableContainer>}
      {!desktop && rows.map((proposal) => (
        <Paper key={proposal.id} variant="outlined" sx={{ p: 2 }}>
          <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1} sx={{ justifyContent: 'space-between' }}>
            <Stack>
              <Typography component="h2" variant="h6" sx={{ overflowWrap: 'anywhere' }}>{proposalTitle(proposal)}</Typography>
              <Typography color="text.secondary">{toolLabel(proposal)}
                {' · '}{formatMcpDate(proposal.createdAt)}</Typography>
            </Stack>
            {viewButton(proposal)}
          </Stack>
        </Paper>
      ))}
      {totalPages > 1 && <Pagination count={totalPages} page={Math.min(page + 1, totalPages)}
        onChange={(_, value) => setPage(value - 1)} />}
      <Dialog open={Boolean(selectedId)} onClose={() => !busy && close()} fullWidth maxWidth="sm">
        <DialogTitle>Détail de la proposition</DialogTitle>
        <DialogContent>
          <Stack spacing={1.5} sx={{ overflowWrap: 'anywhere' }}>
            {selected.isFetching && !detail && <Alert severity="info">Chargement du détail…</Alert>}
            {selected.isError && <Alert severity="error">{mcpError(selected.error)}</Alert>}
            {error && <Alert severity="error">{error}</Alert>}
            {detail && !selected.isError && <>
              <Typography>Client : {detail.clientId}</Typography>
              <Typography>Soumise le {formatMcpDate(detail.createdAt)}</Typography>
              {detail.payload?.code && <Typography>Code GTIN : {detail.payload.code}</Typography>}
              {detail.payload?.number && <Typography>Numéro : {detail.payload.number}</Typography>}
              {detail.payload?.title && <Typography>Titre : {detail.payload.title}</Typography>}
              {detail.payload?.name && <Typography>Nom : {detail.payload.name}</Typography>}
              {detail.payload?.description && <Typography>Description : {detail.payload.description}</Typography>}
              {Boolean(detail.payload?.tags?.length) && <Typography>Étiquettes : {detail.payload?.tags?.join(', ')}</Typography>}
              {detail.decidedAt && <Typography>Décision du {formatMcpDate(detail.decidedAt)} · {detail.decidedBy}</Typography>}
              {detail.reason && <Typography>Motif du refus : {detail.reason}</Typography>}
              {detail.recordId && <Typography>Enregistrement créé : {detail.recordId}</Typography>}
            </>}
            {decision === 'approve' && <Alert severity="info">Confirmer la création de cet enregistrement métier.</Alert>}
            {decision === 'reject' && <TextField label="Motif du refus" value={reason} required multiline minRows={2}
              disabled={busy} slotProps={{ htmlInput: { maxLength: 1000 } }}
              onChange={(event) => setReason(event.target.value)} />}
          </Stack>
        </DialogContent>
        <DialogActions sx={{ flexWrap: 'wrap' }}>
          <Button disabled={busy} onClick={close}>Fermer</Button>
          {detail?.status === 'PENDING' && !selected.isError && (decision ? <>
            <Button disabled={busy} onClick={() => { setDecision(null); setError(null); }}>Annuler la décision</Button>
            <Button variant="contained" color={decision === 'reject' ? 'error' : 'primary'}
              disabled={busy || (decision === 'reject' && !reason.trim())}
              onClick={() => void confirm()}>Confirmer</Button>
          </> : <>
            <Button color="error" onClick={() => setDecision('reject')}>Refuser</Button>
            <Button variant="contained" onClick={() => setDecision('approve')}>Approuver</Button>
          </>)}
        </DialogActions>
      </Dialog>
    </Stack>
  );
};
