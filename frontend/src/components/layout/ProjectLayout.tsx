import React, { useEffect, useState } from 'react';
import { NavLink, Outlet, useParams, Link } from 'react-router-dom';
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
} from 'lucide-react';
import { projectApi } from '../../api/projectApi';
import { Project, ProjectMember } from '../../types';
import { RunModal } from '../common/RunModal';
import { Modal } from '../common/Modal';
import { Badge } from '../common/Badge';
import { useToast } from '../../context/ToastContext';

export const ProjectLayout: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const { showToast } = useToast();
  const [project, setProject] = useState<Project | null>(null);
  const [isRunModalOpen, setIsRunModalOpen] = useState(false);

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
      showToast('Project member added', 'success');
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
      showToast('Member removed', 'success');
      await loadMembers();
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to remove member', 'error');
    }
  };

  useEffect(() => {
    if (id) {
      projectApi.getProjectById(id).then(setProject).catch(console.error);
    }
  }, [id]);

  const navItems = [
    { label: 'Dashboard', path: `/projects/${id}/dashboard`, icon: LayoutDashboard },
    { label: 'API Specs', path: `/projects/${id}/specs`, icon: FileJson },
    { label: 'Environments', path: `/projects/${id}/environments`, icon: Server },
    { label: 'Test Suites', path: `/projects/${id}/suites`, icon: FolderKanban },
    { label: 'Test Cases', path: `/projects/${id}/test-cases`, icon: FileCode2 },
    { label: 'Test Runs', path: `/projects/${id}/runs`, icon: PlayCircle },
    { label: 'Reports', path: `/projects/${id}/reports`, icon: FileBarChart2 },
    { label: 'AI Assistant', path: `/projects/${id}/ai-suggestions`, icon: Sparkles },
  ];

  return (
    <div style={{ display: 'flex', minHeight: 'calc(100vh - 60px)', width: '100%' }}>
      {/* Sidebar */}
      <aside
        style={{
          width: '230px',
          position: 'sticky',
          top: '60px',
          height: 'calc(100vh - 60px)',
          overflowY: 'auto',
          backgroundColor: 'var(--bg-secondary)',
          borderRight: '1px solid var(--border-color)',
          display: 'flex',
          flexDirection: 'column',
          flexShrink: 0,
        }}
      >
        <div style={{ padding: '16px 20px', borderBottom: '1px solid var(--border-subtle)' }}>
          <div style={{ fontSize: '11px', textTransform: 'uppercase', color: 'var(--text-dim)', fontWeight: 600, letterSpacing: '0.05em', marginBottom: '4px' }}>
            Current Project
          </div>
          <h2 style={{ fontSize: '15px', fontWeight: 600, color: 'var(--text-main)', whiteSpace: 'nowrap', overflow: 'hidden', textOverflow: 'ellipsis' }}>
            {project?.name || 'Loading...'}
          </h2>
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
            <span>Project Members</span>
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
            <span>RUN TEST</span>
          </button>
        </div>
      </aside>

      {/* Main Content Area */}
      <main style={{ flex: 1, minWidth: 0, backgroundColor: 'var(--bg-primary)', overflowX: 'hidden' }}>
        {/* Breadcrumb bar */}
        <div
          style={{
            padding: '12px 28px',
            borderBottom: '1px solid var(--border-subtle)',
            backgroundColor: 'rgba(17, 28, 51, 0.4)',
            display: 'flex',
            alignItems: 'center',
            gap: '8px',
            fontSize: '13px',
            color: 'var(--text-dim)',
          }}
        >
          <Link to="/projects" style={{ color: 'var(--text-muted)' }}>Projects</Link>
          <ChevronRight size={14} />
          <span style={{ color: 'var(--text-main)', fontWeight: 500 }}>{project?.name}</span>
        </div>

        <div style={{ padding: '28px', maxWidth: '1400px', margin: '0 auto' }}>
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
        title={`Project Members — ${project?.name || ''}`}
        maxWidth="600px"
      >
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <form onSubmit={handleAddMember} style={{ display: 'grid', gridTemplateColumns: '1fr 120px auto', gap: '8px' }}>
            <input
              type="email"
              value={memberEmail}
              onChange={(e) => setMemberEmail(e.target.value)}
              placeholder="Registered user email..."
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
              {addingMember ? 'Adding...' : 'Invite'}
            </button>
          </form>

          <table>
            <thead>
              <tr>
                <th>Member</th>
                <th>Role</th>
                <th style={{ textAlign: 'right' }}>Action</th>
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
      </Modal>
    </div>
  );
};
