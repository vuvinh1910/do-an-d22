import React from 'react';
import { ChevronLeft, ChevronRight, ChevronsLeft, ChevronsRight } from 'lucide-react';

interface PaginationProps {
  currentPage: number;
  totalItems: number;
  pageSize: number;
  onPageChange: (page: number) => void;
  onPageSizeChange?: (size: number) => void;
  pageSizeOptions?: number[];
  compact?: boolean;
}

export const Pagination: React.FC<PaginationProps> = ({
  currentPage,
  totalItems,
  pageSize,
  onPageChange,
  onPageSizeChange,
  pageSizeOptions = [10, 15, 20, 50, 100],
  compact = false,
}) => {
  const mergedOptions = Array.from(new Set([...pageSizeOptions, pageSize])).sort((a, b) => a - b);
  const totalPages = Math.max(1, Math.ceil(totalItems / pageSize));
  const safePage = Math.min(Math.max(1, currentPage), totalPages);
  const startItem = totalItems === 0 ? 0 : (safePage - 1) * pageSize + 1;
  const endItem = Math.min(safePage * pageSize, totalItems);

  if (totalItems === 0) return null;

  const getPageNumbers = (): (number | '...')[] => {
    if (totalPages <= 7) {
      return Array.from({ length: totalPages }, (_, i) => i + 1);
    }
    const pages: (number | '...')[] = [1];
    if (safePage > 3) pages.push('...');
    const start = Math.max(2, safePage - 1);
    const end = Math.min(totalPages - 1, safePage + 1);
    for (let i = start; i <= end; i++) pages.push(i);
    if (safePage < totalPages - 2) pages.push('...');
    pages.push(totalPages);
    return pages;
  };

  const navBtnStyle = (disabled: boolean): React.CSSProperties => ({
    display: 'inline-flex',
    alignItems: 'center',
    justifyContent: 'center',
    minWidth: compact ? '28px' : '32px',
    height: compact ? '28px' : '32px',
    padding: '0 6px',
    borderRadius: '6px',
    backgroundColor: 'rgba(255,255,255,0.05)',
    border: '1px solid var(--border-color)',
    color: disabled ? 'var(--text-dim)' : 'var(--text-main)',
    opacity: disabled ? 0.45 : 1,
    cursor: disabled ? 'not-allowed' : 'pointer',
    fontSize: '12px',
    fontWeight: 600,
  });

  return (
    <div
      style={{
        display: 'flex',
        justifyContent: 'space-between',
        alignItems: 'center',
        flexWrap: 'wrap',
        gap: '12px',
        padding: compact ? '10px 14px' : '12px 18px',
        borderTop: '1px solid var(--border-color)',
        backgroundColor: 'rgba(17, 28, 51, 0.45)',
      }}
    >
      <div style={{ display: 'flex', alignItems: 'center', gap: '12px', flexWrap: 'wrap' }}>
        <span style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
          Hiển thị <strong style={{ color: 'var(--text-main)' }}>{startItem}–{endItem}</strong> /{' '}
          <strong style={{ color: 'var(--text-main)' }}>{totalItems}</strong>
        </span>

        {onPageSizeChange && (
          <div style={{ display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
            <span style={{ fontSize: '12px', color: 'var(--text-dim)' }}>Số dòng/trang:</span>
            <select
              value={pageSize}
              onChange={(e) => {
                onPageSizeChange(Number(e.target.value));
                onPageChange(1);
              }}
              style={{
                width: 'auto',
                padding: '3px 8px',
                fontSize: '12px',
                height: '28px',
              }}
            >
              {mergedOptions.map((opt) => (
                <option key={opt} value={opt}>
                  {opt}
                </option>
              ))}
            </select>
          </div>
        )}
      </div>

      {totalPages > 1 && (
        <div style={{ display: 'inline-flex', alignItems: 'center', gap: '4px' }}>
          {!compact && (
            <button
              type="button"
              disabled={safePage === 1}
              onClick={() => onPageChange(1)}
              title="First page"
              style={navBtnStyle(safePage === 1)}
            >
              <ChevronsLeft size={14} />
            </button>
          )}
          <button
            type="button"
            disabled={safePage === 1}
            onClick={() => onPageChange(safePage - 1)}
            title="Previous page"
            style={navBtnStyle(safePage === 1)}
          >
            <ChevronLeft size={14} />
          </button>

          {getPageNumbers().map((p, idx) =>
            p === '...' ? (
              <span key={`dots-${idx}`} style={{ padding: '0 6px', color: 'var(--text-dim)', fontSize: '12px' }}>
                ...
              </span>
            ) : (
              <button
                key={p}
                type="button"
                onClick={() => onPageChange(p)}
                style={{
                  ...navBtnStyle(false),
                  backgroundColor: p === safePage ? 'var(--primary)' : 'rgba(255,255,255,0.04)',
                  borderColor: p === safePage ? 'var(--primary)' : 'var(--border-color)',
                  color: p === safePage ? '#fff' : 'var(--text-muted)',
                }}
              >
                {p}
              </button>
            )
          )}

          <button
            type="button"
            disabled={safePage === totalPages}
            onClick={() => onPageChange(safePage + 1)}
            title="Next page"
            style={navBtnStyle(safePage === totalPages)}
          >
            <ChevronRight size={14} />
          </button>
          {!compact && (
            <button
              type="button"
              disabled={safePage === totalPages}
              onClick={() => onPageChange(totalPages)}
              title="Last page"
              style={navBtnStyle(safePage === totalPages)}
            >
              <ChevronsRight size={14} />
            </button>
          )}
        </div>
      )}
    </div>
  );
};
