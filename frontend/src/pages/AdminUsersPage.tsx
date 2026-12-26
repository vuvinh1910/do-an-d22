import React, { useEffect, useMemo, useState } from 'react';
import { Shield, Search, Users, RefreshCw } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { userAdminApi } from '../api/userAdminApi';
import { User } from '../types';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { Pagination } from '../components/common/Pagination';

export const AdminUsersPage: React.FC = () => {
  const { user: currentUser } = useAuth();
  const { showToast } = useToast();

  const [users, setUsers] = useState<User[]>([]);
  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(15);
  const [updatingId, setUpdatingId] = useState<string | null>(null);

  const fetchUsers = async () => {
    setLoading(true);
    try {
      const data = await userAdminApi.listUsers();
      setUsers(data);
    } catch (err: any) {
      showToast(err?.response?.data?.message || 'Failed to load user accounts', 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchUsers();
  }, []);

  const handleStatusChange = async (target: User, newStatus: 'ACTIVE' | 'LOCKED' | 'DISABLED') => {
    setUpdatingId(target.id);
    try {
      const updated = await userAdminApi.updateStatus(target.id, newStatus);
      setUsers((prev) => prev.map((u) => (u.id === updated.id ? updated : u)));
      showToast(`Updated ${target.email} status to ${newStatus}`, 'success');
    } catch (err: any) {
      showToast(err?.response?.data?.message || 'Failed to update status', 'error');
    } finally {
      setUpdatingId(null);
    }
  };

  const handleRoleChange = async (target: User, newRole: 'ADMIN' | 'USER') => {
    setUpdatingId(target.id);
    try {
      const updated = await userAdminApi.updateRole(target.id, newRole);
      setUsers((prev) => prev.map((u) => (u.id === updated.id ? updated : u)));
      showToast(`Updated ${target.email} role to ${newRole}`, 'success');
    } catch (err: any) {
      showToast(err?.response?.data?.message || 'Failed to update role', 'error');
    } finally {
      setUpdatingId(null);
    }
  };

  const filteredUsers = useMemo(() => {
    const q = search.trim().toLowerCase();
    return users.filter((u) => {
      const st = (u.status || 'ACTIVE').toUpperCase();
      if (statusFilter !== 'ALL' && st !== statusFilter) return false;
      if (!q) return true;
      return u.email.toLowerCase().includes(q) || (u.fullName || '').toLowerCase().includes(q);
    });
  }, [users, search, statusFilter]);

  useEffect(() => {
    setPage(1);
  }, [search, statusFilter]);

  const paginatedUsers = useMemo(() => {
    const start = (page - 1) * pageSize;
    return filteredUsers.slice(start, start + pageSize);
  }, [filteredUsers, page, pageSize]);

  const counts = useMemo(() => {
    let active = 0;
    let locked = 0;
    let disabled = 0;
    let admins = 0;
    for (const u of users) {
      const st = (u.status || 'ACTIVE').toUpperCase();
      if (st === 'ACTIVE') active++;
      else if (st === 'LOCKED') locked++;
      else if (st === 'DISABLED') disabled++;
      if ((u.role || '').toUpperCase() === 'ADMIN') admins++;
    }
    return { total: users.length, active, locked, disabled, admins };
  }, [users]);

  if (currentUser?.role !== 'ADMIN') {
    return (
      <div style={{ maxWidth: '720px', margin: '48px auto', padding: '0 24px' }}>
        <div className="card" style={{ textAlign: 'center', padding: '40px 24px' }}>
          <Shield size={40} color="#f87171" style={{ marginBottom: '12px' }} />
          <h2 style={{ fontSize: '18px', fontWeight: 600, marginBottom: '8px' }}>Administrator Access Required</h2>
          <p style={{ color: 'var(--text-muted)', fontSize: '14px' }}>
            Only system administrators (ADMIN role) can view and manage platform user accounts and statuses.
          </p>
        </div>
      </div>
    );
  }

  return (
    <div style={{ maxWidth: '1200px', margin: '0 auto', padding: '32px 24px', display: 'flex', flexDirection: 'column', gap: '20px' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px' }}>
        <div>
          <h1 style={{ fontSize: '24px', fontWeight: 700, display: 'flex', alignItems: 'center', gap: '10px', marginBottom: '4px' }}>
            <Users size={24} color="var(--primary)" />
            User & Account Management
          </h1>
          <p style={{ color: 'var(--text-muted)', fontSize: '14px' }}>
            Manage system roles (ADMIN / USER) and account statuses (ACTIVE / LOCKED / DISABLED).
          </p>
        </div>
        <button
          onClick={fetchUsers}
          style={{
            display: 'inline-flex',
            alignItems: 'center',
            gap: '6px',
            padding: '8px 14px',
            backgroundColor: 'var(--bg-secondary)',
            border: '1px solid var(--border-color)',
            color: 'var(--text-main)',
            borderRadius: 'var(--radius)',
            fontSize: '13px',
          }}
        >
          <RefreshCw size={14} />
          Refresh
        </button>
      </div>

      {/* Summary Stats */}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(160px, 1fr))', gap: '12px' }}>
        <div className="card">
          <div style={{ fontSize: '12px', color: 'var(--text-muted)' }}>Total Accounts</div>
          <div style={{ fontSize: '24px', fontWeight: 700, marginTop: '4px' }}>{counts.total}</div>
        </div>
        <div className="card">
          <div style={{ fontSize: '12px', color: 'var(--text-muted)' }}>Active</div>
          <div style={{ fontSize: '24px', fontWeight: 700, marginTop: '4px', color: '#34d399' }}>{counts.active}</div>
        </div>
        <div className="card">
          <div style={{ fontSize: '12px', color: 'var(--text-muted)' }}>Locked / Disabled</div>
          <div style={{ fontSize: '24px', fontWeight: 700, marginTop: '4px', color: '#fbbf24' }}>{counts.locked + counts.disabled}</div>
        </div>
        <div className="card">
          <div style={{ fontSize: '12px', color: 'var(--text-muted)' }}>System Admins</div>
          <div style={{ fontSize: '24px', fontWeight: 700, marginTop: '4px', color: '#818cf8' }}>{counts.admins}</div>
        </div>
      </div>

      {/* Filter Bar */}
      <div className="card" style={{ display: 'flex', gap: '12px', flexWrap: 'wrap', alignItems: 'center' }}>
        <div style={{ position: 'relative', flex: '1 1 260px' }}>
          <Search size={16} color="var(--text-muted)" style={{ position: 'absolute', left: '12px', top: '50%', transform: 'translateY(-50%)' }} />
          <input
            type="text"
            placeholder="Search by name or email..."
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            style={{ paddingLeft: '36px' }}
          />
        </div>
        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          style={{ width: '180px' }}
        >
          <option value="ALL">All Statuses</option>
          <option value="ACTIVE">ACTIVE</option>
          <option value="LOCKED">LOCKED</option>
          <option value="DISABLED">DISABLED</option>
        </select>
      </div>

      {/* Users Table */}
      <div className="card" style={{ padding: 0, overflow: 'hidden' }}>
        {loading ? (
          <LoadingSpinner message="Loading user accounts..." />
        ) : (
          <div className="table-scroll">
            <table style={{ width: '100%', minWidth: '760px', borderCollapse: 'collapse', fontSize: '13px' }}>
              <thead>
                <tr style={{ backgroundColor: 'var(--bg-secondary)', borderBottom: '1px solid var(--border-color)', textAlign: 'left' }}>
                  <th style={{ padding: '12px 16px' }}>User</th>
                  <th style={{ padding: '12px 16px', whiteSpace: 'nowrap' }}>System Role</th>
                  <th style={{ padding: '12px 16px', whiteSpace: 'nowrap' }}>Account Status</th>
                  <th style={{ padding: '12px 16px', whiteSpace: 'nowrap' }}>Created At</th>
                </tr>
              </thead>
              <tbody>
                {paginatedUsers.map((u) => {
                  const isSelf = u.id === currentUser?.id;
                  const status = (u.status || 'ACTIVE').toUpperCase();
                  const statusStyle =
                    status === 'ACTIVE'
                      ? { bg: 'rgba(16, 185, 129, 0.15)', color: '#34d399' }
                      : status === 'LOCKED'
                      ? { bg: 'rgba(245, 158, 11, 0.15)', color: '#fbbf24' }
                      : { bg: 'rgba(239, 68, 68, 0.15)', color: '#f87171' };

                  return (
                    <tr key={u.id} style={{ borderBottom: '1px solid var(--border-color)' }}>
                      <td style={{ padding: '12px 16px' }}>
                        <div style={{ fontWeight: 600 }}>
                          {u.fullName}{' '}
                          {isSelf && (
                            <span style={{ fontSize: '11px', color: 'var(--primary)', fontWeight: 600 }}>(You)</span>
                          )}
                        </div>
                        <div style={{ fontSize: '12px', color: 'var(--text-muted)' }}>{u.email}</div>
                      </td>
                      <td style={{ padding: '12px 16px' }}>
                        <select
                          value={(u.role || 'USER').toUpperCase()}
                          disabled={isSelf || updatingId === u.id}
                          onChange={(e) => handleRoleChange(u, e.target.value as 'ADMIN' | 'USER')}
                          style={{ width: '120px', padding: '6px 8px', opacity: isSelf ? 0.6 : 1 }}
                        >
                          <option value="USER">USER</option>
                          <option value="ADMIN">ADMIN</option>
                        </select>
                      </td>
                      <td style={{ padding: '12px 16px' }}>
                        <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                          <span
                            style={{
                              padding: '3px 9px',
                              borderRadius: '999px',
                              fontSize: '11px',
                              fontWeight: 600,
                              backgroundColor: statusStyle.bg,
                              color: statusStyle.color,
                              minWidth: '74px',
                              textAlign: 'center',
                            }}
                          >
                            {status}
                          </span>
                          <select
                            value={status}
                            disabled={isSelf || updatingId === u.id}
                            onChange={(e) => handleStatusChange(u, e.target.value as 'ACTIVE' | 'LOCKED' | 'DISABLED')}
                            style={{ width: '130px', padding: '6px 8px', opacity: isSelf ? 0.6 : 1 }}
                          >
                            <option value="ACTIVE">ACTIVE</option>
                            <option value="LOCKED">LOCKED</option>
                            <option value="DISABLED">DISABLED</option>
                          </select>
                        </div>
                      </td>
                      <td style={{ padding: '12px 16px', color: 'var(--text-muted)', whiteSpace: 'nowrap' }}>
                        {u.createdAt ? new Date(u.createdAt).toLocaleString() : '—'}
                      </td>
                    </tr>
                  );
                })}
                {filteredUsers.length === 0 && (
                  <tr>
                    <td colSpan={4} style={{ padding: '32px', textAlign: 'center', color: 'var(--text-muted)' }}>
                      No accounts match the current filter.
                    </td>
                  </tr>
                )}
              </tbody>
            </table>
          </div>
        )}
        {!loading && filteredUsers.length > 0 && (
          <Pagination
            currentPage={page}
            totalItems={filteredUsers.length}
            pageSize={pageSize}
            onPageChange={setPage}
            onPageSizeChange={setPageSize}
          />
        )}
      </div>
    </div>
  );
};
