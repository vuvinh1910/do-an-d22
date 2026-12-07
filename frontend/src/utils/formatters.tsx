import { Badge } from '../components/common/Badge';

export const renderStatusBadge = (status: string) => {
  const s = (status || '').toUpperCase();
  switch (s) {
    case 'PASSED':
    case 'COMPLETED':
      return <Badge variant="success">{s}</Badge>;
    case 'FAILED':
    case 'ERROR':
      return <Badge variant="danger">{s}</Badge>;
    case 'RUNNING':
      return <Badge variant="info">{s}</Badge>;
    case 'QUEUED':
      return <Badge variant="warning">{s}</Badge>;
    case 'CANCELLED':
    case 'SKIPPED':
    default:
      return <Badge variant="neutral">{s || 'UNKNOWN'}</Badge>;
  }
};

export const renderTestTypeBadge = (testType: string) => {
  const t = (testType || '').toUpperCase();
  switch (t) {
    case 'VALID':
      return <Badge variant="success">{t}</Badge>;
    case 'BOUNDARY':
      return <Badge variant="info">{t}</Badge>;
    case 'NEGATIVE':
    case 'TYPE_ERROR':
    case 'MISSING_REQUIRED':
      return <Badge variant="warning">{t}</Badge>;
    case 'AUTH':
      return <Badge variant="danger">{t}</Badge>;
    default:
      return <Badge variant="neutral">{t || 'CUSTOM'}</Badge>;
  }
};

export const formatDuration = (ms?: number): string => {
  if (!ms || ms <= 0) return '0 ms';
  if (ms < 1000) return `${ms} ms`;
  return `${(ms / 1000).toFixed(2)} s`;
};

export const formatDateTime = (iso?: string): string => {
  if (!iso) return '—';
  try {
    return new Date(iso).toLocaleString();
  } catch {
    return iso;
  }
};
