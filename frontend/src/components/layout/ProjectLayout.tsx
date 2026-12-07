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
} from 'lucide-react';
import { projectApi } from '../../api/projectApi';
import { Project } from '../../types';
import { RunModal } from '../common/RunModal';

export const ProjectLayout: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const [project, setProject] = useState<Project | null>(null);
  const [isRunModalOpen, setIsRunModalOpen] = useState(false);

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
  ];

  return (
    <div style={{ display: 'flex', minHeight: 'calc(100vh - 60px)' }}>
      {/* Sidebar */}
      <aside
        style={{
          width: '240px',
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

        {/* Quick Run Test Button */}
        <div style={{ padding: '16px', borderTop: '1px solid var(--border-subtle)' }}>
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
      <main style={{ flex: 1, backgroundColor: 'var(--bg-primary)', overflowY: 'auto' }}>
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
    </div>
  );
};
