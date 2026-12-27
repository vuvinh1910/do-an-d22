import React from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Layers, LogOut, User as UserIcon, FolderGit2, Shield } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';

export const Navbar: React.FC = () => {
  const { user, logout, isAuthenticated } = useAuth();
  const navigate = useNavigate();

  const handleLogout = () => {
    logout();
    navigate('/login');
  };

  return (
    <header
      style={{
        height: '60px',
        backgroundColor: 'var(--bg-secondary)',
        borderBottom: '1px solid var(--border-color)',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'space-between',
        padding: '0 24px',
        position: 'sticky',
        top: 0,
        zIndex: 100,
      }}
    >
      <div style={{ display: 'flex', alignItems: 'center', gap: '20px' }}>
        <Link to="/projects" style={{ display: 'flex', alignItems: 'center', gap: '10px', textDecoration: 'none' }}>
          <div
            style={{
              padding: '6px',
              borderRadius: '8px',
              backgroundColor: 'var(--primary-light)',
              display: 'flex',
              alignItems: 'center',
            }}
          >
            <Layers color="var(--primary)" size={20} />
          </div>
          <span style={{ fontSize: '16px', fontWeight: 700, color: 'var(--text-main)', letterSpacing: '-0.01em', whiteSpace: 'nowrap' }}>
            Nền tảng Kiểm thử OpenAPI
          </span>
        </Link>

        {isAuthenticated && (
          <nav style={{ display: 'flex', alignItems: 'center', gap: '12px', marginLeft: '16px' }}>
            <Link
              to="/projects"
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: '6px',
                fontSize: '13px',
                fontWeight: 500,
                color: 'var(--text-muted)',
                padding: '6px 12px',
                borderRadius: 'var(--radius)',
                textDecoration: 'none',
              }}
            >
              <FolderGit2 size={16} />
              <span>Dự án</span>
            </Link>
            {user?.role === 'ADMIN' && (
              <Link
                to="/admin/users"
                style={{
                  display: 'flex',
                  alignItems: 'center',
                  gap: '6px',
                  fontSize: '13px',
                  fontWeight: 500,
                  color: '#818cf8',
                  padding: '6px 12px',
                  borderRadius: 'var(--radius)',
                  textDecoration: 'none',
                }}
              >
                <Shield size={16} />
                <span>Tài khoản</span>
              </Link>
            )}
          </nav>
        )}
      </div>

      <div style={{ display: 'flex', alignItems: 'center', gap: '16px' }}>
        {isAuthenticated ? (
          <>
            <Link
              to="/account"
              title="Tài khoản & Bảo mật"
              style={{ display: 'flex', alignItems: 'center', gap: '8px', color: 'var(--text-muted)', fontSize: '13px', textDecoration: 'none' }}
            >
              <div
                style={{
                  width: '28px',
                  height: '28px',
                  borderRadius: '50%',
                  backgroundColor: 'var(--border-color)',
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                }}
              >
                <UserIcon size={16} color="var(--text-main)" />
              </div>
              <span style={{ color: 'var(--text-main)', fontWeight: 500, whiteSpace: 'nowrap' }}>{user?.fullName || user?.email}</span>
              {user?.role === 'ADMIN' && (
                <span
                  style={{
                    fontSize: '10px',
                    fontWeight: 700,
                    padding: '2px 6px',
                    borderRadius: '999px',
                    backgroundColor: 'rgba(99, 102, 241, 0.2)',
                    color: '#818cf8',
                  }}
                >
                  ADMIN
                </span>
              )}
            </Link>

            <button
              onClick={handleLogout}
              title="Đăng xuất"
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: '6px',
                padding: '6px 12px',
                backgroundColor: 'rgba(239, 68, 68, 0.1)',
                color: '#f87171',
                borderRadius: 'var(--radius)',
                fontSize: '13px',
                fontWeight: 500,
              }}
            >
              <LogOut size={16} />
              <span>Đăng xuất</span>
            </button>
          </>
        ) : (
          <div style={{ display: 'flex', gap: '10px' }}>
            <Link
              to="/login"
              style={{
                padding: '6px 14px',
                color: 'var(--text-main)',
                fontSize: '14px',
                textDecoration: 'none',
              }}
            >
              Đăng nhập
            </Link>
            <Link
              to="/register"
              style={{
                padding: '6px 14px',
                backgroundColor: 'var(--primary)',
                color: '#fff',
                borderRadius: 'var(--radius)',
                fontSize: '14px',
                fontWeight: 500,
                textDecoration: 'none',
              }}
            >
              Đăng ký
            </Link>
          </div>
        )}
      </div>
    </header>
  );
};
