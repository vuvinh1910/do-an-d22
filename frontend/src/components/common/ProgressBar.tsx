import React from 'react';

interface ProgressBarProps {
  passed: number;
  failed: number;
  total: number;
  height?: number;
}

export const ProgressBar: React.FC<ProgressBarProps> = ({ passed, failed, total, height = 8 }) => {
  const passedPct = total > 0 ? (passed / total) * 100 : 0;
  const failedPct = total > 0 ? (failed / total) * 100 : 0;

  return (
    <div
      style={{
        width: '100%',
        height: `${height}px`,
        backgroundColor: 'rgba(100, 116, 139, 0.2)',
        borderRadius: '999px',
        overflow: 'hidden',
        display: 'flex',
      }}
    >
      <div
        style={{
          width: `${passedPct}%`,
          backgroundColor: 'var(--success)',
          transition: 'width 0.3s ease',
        }}
      />
      <div
        style={{
          width: `${failedPct}%`,
          backgroundColor: 'var(--danger)',
          transition: 'width 0.3s ease',
        }}
      />
    </div>
  );
};
