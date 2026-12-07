import React from 'react';

interface BadgeProps {
  children: React.ReactNode;
  variant?: 'success' | 'danger' | 'warning' | 'info' | 'neutral' | 'method';
  method?: string;
  size?: 'sm' | 'md';
}

export const Badge: React.FC<BadgeProps> = ({ children, variant, method, size = 'sm' }) => {
  let bg = 'rgba(100, 116, 139, 0.15)';
  let color = '#94a3b8';
  let border = 'rgba(100, 116, 139, 0.25)';

  if (method) {
    const m = method.toUpperCase();
    if (m === 'GET') {
      bg = 'rgba(16, 185, 129, 0.15)';
      color = '#34d399';
      border = 'rgba(16, 185, 129, 0.3)';
    } else if (m === 'POST') {
      bg = 'rgba(59, 130, 246, 0.15)';
      color = '#60a5fa';
      border = 'rgba(59, 130, 246, 0.3)';
    } else if (m === 'PUT' || m === 'PATCH') {
      bg = 'rgba(245, 158, 11, 0.15)';
      color = '#fbbf24';
      border = 'rgba(245, 158, 11, 0.3)';
    } else if (m === 'DELETE') {
      bg = 'rgba(239, 68, 68, 0.15)';
      color = '#f87171';
      border = 'rgba(239, 68, 68, 0.3)';
    }
  } else {
    switch (variant) {
      case 'success':
        bg = 'var(--success-bg)';
        color = '#34d399';
        border = 'rgba(16, 185, 129, 0.3)';
        break;
      case 'danger':
        bg = 'var(--danger-bg)';
        color = '#f87171';
        border = 'rgba(239, 68, 68, 0.3)';
        break;
      case 'warning':
        bg = 'var(--warning-bg)';
        color = '#fbbf24';
        border = 'rgba(245, 158, 11, 0.3)';
        break;
      case 'info':
        bg = 'var(--info-bg)';
        color = '#38bdf8';
        border = 'rgba(6, 182, 212, 0.3)';
        break;
      default:
        break;
    }
  }

  const padding = size === 'sm' ? '2px 8px' : '4px 10px';
  const fontSize = size === 'sm' ? '12px' : '13px';

  return (
    <span
      style={{
        display: 'inline-flex',
        alignItems: 'center',
        gap: '4px',
        padding,
        backgroundColor: bg,
        color,
        border: `1px solid ${border}`,
        borderRadius: '6px',
        fontSize,
        fontWeight: 600,
        letterSpacing: '0.02em',
        textTransform: 'uppercase',
      }}
    >
      {children}
    </span>
  );
};
