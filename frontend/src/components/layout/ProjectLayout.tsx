import React, { useEffect, useMemo, useState } from 'react';
import { NavLink, Outlet, useParams, Link, useLocation, useNavigate } from 'react-router-dom';
import {
  LayoutDashboard,
  FileJson,
  Server,
  FolderKanban,
  FileCode2,
  PlayCircle,
  FileBarChart2,
  ChevronRight,
  Sparkles,
  Users,
  Trash2,
  Menu,
  X,
} from 'lucide-react';
import { projectApi } from '../../api/projectApi';
import { Project, ProjectMember } from '../../types';
import { RunModal } from '../common/RunModal';
import { Modal } from '../common/Modal';
import { Badge } from '../common/Badge';
import { useToast } from '../../context/ToastContext';

export const ProjectLayout: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const location = useLocation();
  const navigate = useNavigate();
  const { showToast } = useToast();

  const [project, setProject] = useState<Project | null>(null);
  const [allProjects, setAllProjects] = useState<Project[]>([]);
  const [isRunModalOpen, setIsRunModalOpen] = useState(false);
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);

  // Members modal state
  const [isMembersOpen, setIsMembersOpen] = useState(false);
  const [members, setMembers] = useState<ProjectMember[]>([]);
  const [memberEmail, setMemberEmail] = useState('');
  const [memberRole, setMemberRole] = useState('MEMBER');
  const [addingMember, setAddingMember] = useState(false);

  const loadMembers = async () => {
    if (!id) return;
    try {
      const list = await projectApi.getMembers(id);
      setMembers(list);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to load members', 'error');
    }
  };

  const openMembersModal = () => {
    setIsMembersOpen(true);
    loadMembers();
  };

  const handleAddMember = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!id || !memberEmail.trim()) return;
    setAddingMember(true);
    try {
      await projectApi.addMember(id, { email: memberEmail.trim(), role: memberRole });
      showToast('Đã mời thành viên vào dự án!', 'success');
      setMemberEmail('');
      await loadMembers();
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to add member', 'error');
    } finally {
      setAddingMember(false);
    }
  };

  const handleRemoveMember = async (memberUserId: string) => {
    if (!id) return;
    try {
      await projectApi.removeMember(id, memberUserId);
      showToast('Đã xóa thành viên khỏi dự án', 'success');
      await loadMembers();
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to remove member', 'error');
    }
  };

  useEffect(() => {
    if (id) {
      projectApi.getProjectById(id).then(setProject).catch(console.error);
    }
    projectApi.getProjects().then(setAllProjects).catch(console.error);
  }, [id]);

  // Close mobile sidebar when route changes
  useEffect(() => {
    setMobileMenuOpen(false);
  }, [location.pathname]);

  const navItems = useMemo(
    () => [
      { label: 'Tổng quan', segment: 'dashboard', path: `/projects/${id}/dashboard`, icon: LayoutDashboard },
      { label: 'Đặc tả API (Specs)', segment: 'specs', path: `/projects/${id}/specs`, icon: FileJson },
      { label: 'Môi trường & Biến', segment: 'environments', path: `/projects/${id}/environments`, icon: Server },
      { label: 'Bộ kiểm thử (Suites)', segment: 'suites', path: `/projects/${id}/suites`, icon: FolderKanban },
      { label: 'Ca kiểm thử (Cases)', segment: 'test-cases', path: `/projects/${id}/test-cases`, icon: FileCode2 },
      { label: 'Lịch sử chạy (Runs)', segment: 'runs', path: `/projects/${id}/runs`, icon: PlayCircle },
      { label: 'Báo cáo & Thống kê', segment: 'reports', path: `/projects/${id}/reports`, icon: FileBarChart2 },
      { label: 'Trợ lý AI', segment: 'ai-suggestions', path: `/projects/${id}/ai-suggestions`, icon: Sparkles },
    ],
    [id]
  );

  const currentSectionLabel = useMemo(() => {
    const matched = navItems.find((item) => location.pathname.includes(`/${item.segment}`));
    if (location.pathname.match(/\/runs\/[^/]+$/)) return 'Chi tiết lần chạy';
    return matched?.label || 'Dự án';
  }, [location.pathname, navItems]);

  const handleSwitchProject = (newProjectId: string) => {
    if (!newProjectId || newProjectId === id) return;
    const matched = navItems.find((item) => location.pathname.includes(`/${item.segment}`));
    const targetSegment = matched?.segment || 'dashboard';
    navigate(`/projects/${newProjectId}/${targetSegment}`);
  };

  return (
    <div style={{ display: 'flex', minHeight: 'calc(100vh - 60px)', width: '100%', position: 'relative' }}>
      {/* Mobile backdrop */}
      {mobileMenuOpen && (
        <div
          className="mobile-sidebar-backdrop"
          onClick={() => setMobileMenuOpen(false)}
          style={{
            position: 'fixed',
            inset: 0,
            top: '60px',
            backgroundColor: 'rgba(0,0,0,0.6)',
            zIndex: 85,
          }}
        />
      )}

      {/* Sidebar */}
      <aside className={`project-sidebar ${mobileMenuOpen ? 'open' : ''}`}>
        <div style={{ padding: '14px 16px', borderBottom: '1px solid var(--border-subtle)', display: 'flex', flexDirection: 'column', gap: '8px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <span style={{ fontSize: '11px', textTransform: 'uppercase', color: 'var(--text-dim)', fontWeight: 600, letterSpacing: '0.05em' }}>
              Dự án hiện tại
            </span>
            <button
              className="mobile-only-btn"
              onClick={() => setMobileMenuOpen(false)}
              style={{ background: 'transparent', color: 'var(--text-muted)', padding: '2px' }}
            >
              <X size={16} />
            </button>
          </div>

          {allProjects.length > 1 ? (
            <select
              value={id || ''}
              onChange={(e) => handleSwitchProject(e.target.value)}
              style={{ fontSize: '13px', fontWeight: 600, padding: '6px 10px' }}
              title="Chuyển nhanh sang Project khác"
            >
              {allProjects.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.name}
                </option>
              ))}
            </select>
          ) : (
            <h2 style={{ fontSize: '15px', fontWeight: 600, color: 'var(--text-main)', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
              {project?.name || 'Loading...'}
            </h2>
          )}
        </div>

        {/* Navigation list */}
        <nav style={{ padding: '12px 8px', display: 'flex', flexDirection: 'column', gap: '4px', flex: 1 }}>
          {navItems.map((item) => {
            const Icon = item.icon;
            return (
              <NavLink
                key={item.path}
                to={item.path}
                style={({ isActive }) => ({
                  display: 'flex',
                  alignItems: 'center',
                  gap: '10px',
                  padding: '10px 14px',
                  borderRadius: 'var(--radius)',
                  fontSize: '14px',
                  fontWeight: isActive ? 600 : 500,
                  color: isActive ? 'var(--text-main)' : 'var(--text-muted)',
                  backgroundColor: isActive ? 'var(--bg-card-hover)' : 'transparent',
                  borderLeft: isActive ? '3px solid var(--primary)' : '3px solid transparent',
                  textDecoration: 'none',
                })}
              >
                <Icon size={18} color="var(--primary)" />
                <span>{item.label}</span>
              </NavLink>
            );
          })}
        </nav>

        {/* Quick Run Test & Members Buttons */}
        <div style={{ padding: '16px', borderTop: '1px solid var(--border-subtle)', display: 'flex', flexDirection: 'column', gap: '8px' }}>
          <button
            onClick={openMembersModal}
            style={{
              width: '100%',
              padding: '8px 14px',
              backgroundColor: 'rgba(255,255,255,0.05)',
              color: 'var(--text-main)',
              borderRadius: 'var(--radius)',
              fontSize: '13px',
              fontWeight: 600,
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              gap: '8px',
            }}
          >
            <Users size={15} />
            <span>Thành viên dự án</span>
          </button>
          <button
            onClick={() => setIsRunModalOpen(true)}
            style={{
              width: '100%',
              padding: '10px 16px',
              backgroundColor: 'var(--success)',
              color: '#fff',
              borderRadius: 'var(--radius)',
              fontSize: '14px',
              fontWeight: 600,
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
              gap: '8px',
              boxShadow: '0 4px 12px rgba(16, 185, 129, 0.25)',
            }}
          >
            <PlayCircle size={18} />
            <span>CHẠY KIỂM THỬ</span>
          </button>
        </div>
      </aside>

      {/* Main Content Area */}
      <main style={{ flex: 1, minWidth: 0, backgroundColor: 'var(--bg-primary)', overflowX: 'hidden' }}>
        {/* Breadcrumb bar */}
        <div
          style={{
            padding: '11px 24px',
            borderBottom: '1px solid var(--border-subtle)',
            backgroundColor: 'rgba(17, 28, 51, 0.45)',
            display: 'flex',
            alignItems: 'center',
            justifyContent: 'space-between',
            gap: '12px',
          }}
        >
          <div style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: '13px', color: 'var(--text-dim)', minWidth: 0 }}>
            <button
              className="mobile-only-btn"
              onClick={() => setMobileMenuOpen(true)}
              style={{
                padding: '5px 8px',
                borderRadius: '6px',
                backgroundColor: 'rgba(255,255,255,0.06)',
                color: 'var(--text-main)',
                alignItems: 'center',
                gap: '4px',
              }}
            >
              <Menu size={16} />
            </button>
            <Link to="/projects" style={{ color: 'var(--text-muted)', whiteSpace: 'nowrap' }}>Dự án</Link>
            <ChevronRight size={14} style={{ flexShrink: 0 }} />
            <Link
              to={`/projects/${id}/dashboard`}
              style={{ color: 'var(--text-muted)', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis', maxWidth: '240px' }}
            >
              {project?.name}
            </Link>
            <ChevronRight size={14} style={{ flexShrink: 0 }} />
            <span style={{ color: 'var(--text-main)', fontWeight: 600, whiteSpace: 'nowrap' }}>
              {currentSectionLabel}
            </span>
          </div>
        </div>

        <div style={{ padding: '24px 28px', maxWidth: '1400px', margin: '0 auto' }}>
          <Outlet context={{ project, openRunModal: () => setIsRunModalOpen(true) }} />
        </div>
      </main>

      {id && (
        <RunModal
          isOpen={isRunModalOpen}
          onClose={() => setIsRunModalOpen(false)}
          projectId={id}
        />
      )}

      <Modal
        isOpen={isMembersOpen}
        onClose={() => setIsMembersOpen(false)}
        title={`Thành viên dự án — ${project?.name || ''}`}
        maxWidth="640px"
      >
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <div style={{ padding: '10px 12px', borderRadius: 'var(--radius)', backgroundColor: 'rgba(59,130,246,0.08)', border: '1px solid rgba(59,130,246,0.22)', fontSize: '12px', color: 'var(--text-muted)', lineHeight: 1.5 }}>
            <strong style={{ color: '#93c5fd' }}>Phân quyền dự án (RBAC):</strong>{' '}
            <code>OWNER</code> (toàn quyền + xóa dự án) • <code>ADMIN</code> (quản lý thành viên + cấu hình) •{' '}
            <code>MEMBER</code> (tạo/sửa/chạy test) • <code>VIEWER</code> (chỉ xem báo cáo, không sửa/chạy).
          </div>

          <form onSubmit={handleAddMember} style={{ display: 'grid', gridTemplateColumns: '1fr 125px auto', gap: '8px' }}>
            <input
              type="email"
              value={memberEmail}
              onChange={(e) => setMemberEmail(e.target.value)}
              placeholder="Email tài khoản đã đăng ký..."
              required
            />
            <select value={memberRole} onChange={(e) => setMemberRole(e.target.value)}>
              <option value="ADMIN">ADMIN</option>
              <option value="MEMBER">MEMBER</option>
              <option value="VIEWER">VIEWER</option>
            </select>
            <button
              type="submit"
              disabled={addingMember}
              style={{
                padding: '8px 14px',
                backgroundColor: 'var(--primary)',
                color: '#fff',
                borderRadius: 'var(--radius)',
                fontSize: '13px',
                fontWeight: 600,
              }}
            >
              {addingMember ? 'Đang thêm...' : 'Mời'}
            </button>
          </form>

          <div className="table-scroll">
            <table>
              <thead>
                <tr>
                  <th>Thành viên</th>
                  <th>Vai trò</th>
                  <th style={{ textAlign: 'right' }}>Thao tác</th>
                </tr>
              </thead>
              <tbody>
                {members.map((m) => (
                  <tr key={m.id}>
                    <td>
                      <div style={{ fontWeight: 500 }}>{m.fullName}</div>
                      <div style={{ fontSize: '12px', color: 'var(--text-dim)' }}>{m.email}</div>
                    </td>
                    <td>
                      <Badge variant={m.role === 'OWNER' ? 'info' : m.role === 'ADMIN' ? 'warning' : 'neutral'}>
                        {m.role}
                      </Badge>
                    </td>
                    <td style={{ textAlign: 'right' }}>
                      {m.role !== 'OWNER' && (
                        <button
                          onClick={() => handleRemoveMember(m.userId)}
                          style={{
                            padding: '5px 8px',
                            backgroundColor: 'rgba(239,68,68,0.1)',
                            color: '#f87171',
                            borderRadius: '6px',
                          }}
                        >
                          <Trash2 size={14} />
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      </Modal>
    </div>
  );
};
