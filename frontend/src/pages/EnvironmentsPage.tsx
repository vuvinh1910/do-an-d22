import React, { useEffect, useState } from 'react';
import { useParams } from 'react-router-dom';
import {
  Plus,
  Server,
  Edit3,
  Trash2,
  Star,
  KeyRound,
  Eye,
  EyeOff,
  Lock,
  Copy,
  Check,
  Search,
} from 'lucide-react';
import { environmentApi } from '../api/environmentApi';
import { Environment, EnvironmentVariable } from '../types';
import { useToast } from '../context/ToastContext';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { EmptyState } from '../components/common/EmptyState';
import { Modal } from '../components/common/Modal';
import { Badge } from '../components/common/Badge';
import { Pagination } from '../components/common/Pagination';

export const EnvironmentsPage: React.FC = () => {
  const { id: projectId } = useParams<{ id: string }>();
  const { showToast } = useToast();

  const [environments, setEnvironments] = useState<Environment[]>([]);
  const [selectedEnv, setSelectedEnv] = useState<Environment | null>(null);
  const [variables, setVariables] = useState<EnvironmentVariable[]>([]);
  const [revealSecrets, setRevealSecrets] = useState(false);

  const [loading, setLoading] = useState(true);
  const [varsLoading, setVarsLoading] = useState(false);
  const [varSearch, setVarSearch] = useState('');
  const [varPage, setVarPage] = useState(1);
  const [varPageSize, setVarPageSize] = useState(10);
  const [copiedVarId, setCopiedVarId] = useState<string | null>(null);

  // Env modal
  const [isEnvModalOpen, setIsEnvModalOpen] = useState(false);
  const [editingEnv, setEditingEnv] = useState<Environment | null>(null);
  const [envName, setEnvName] = useState('');
  const [baseUrl, setBaseUrl] = useState('');
  const [isDefault, setIsDefault] = useState(false);
  const [savingEnv, setSavingEnv] = useState(false);

  // Var modal
  const [isVarModalOpen, setIsVarModalOpen] = useState(false);
  const [editingVar, setEditingVar] = useState<EnvironmentVariable | null>(null);
  const [varKey, setVarKey] = useState('');
  const [varValue, setVarValue] = useState('');
  const [varSecret, setVarSecret] = useState(false);
  const [savingVar, setSavingVar] = useState(false);

  const loadEnvironments = async (selectId?: string) => {
    if (!projectId) return;
    setLoading(true);
    try {
      const list = await environmentApi.getEnvironments(projectId);
      setEnvironments(list);
      const target =
        list.find((e) => e.id === (selectId || selectedEnv?.id)) ||
        list.find((e) => e.isDefault) ||
        list[0] ||
        null;
      setSelectedEnv(target);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không tải được danh sách môi trường', 'error');
    } finally {
      setLoading(false);
    }
  };

  const loadVariables = async (envId: string, reveal: boolean) => {
    setVarsLoading(true);
    try {
      const list = await environmentApi.getVariables(envId, reveal);
      setVariables(list);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không tải được danh sách biến', 'error');
    } finally {
      setVarsLoading(false);
    }
  };

  useEffect(() => {
    loadEnvironments();
  }, [projectId]);

  useEffect(() => {
    setVarPage(1);
    setVarSearch('');
    if (selectedEnv) {
      loadVariables(selectedEnv.id, revealSecrets);
    } else {
      setVariables([]);
    }
  }, [selectedEnv?.id, revealSecrets]);

  const handleCopyPlaceholder = async (v: EnvironmentVariable) => {
    const token = `{{${v.key}}}`;
    try {
      await navigator.clipboard.writeText(token);
      setCopiedVarId(v.id);
      showToast(`Đã copy ${token}`, 'success');
      setTimeout(() => setCopiedVarId(null), 1600);
    } catch {
      showToast('Không thể copy tự động', 'error');
    }
  };

  const openCreateEnv = () => {
    setEditingEnv(null);
    setEnvName('Development');
    setBaseUrl('http://sample-api:8088');
    setIsDefault(environments.length === 0);
    setIsEnvModalOpen(true);
  };

  const openEditEnv = (env: Environment) => {
    setEditingEnv(env);
    setEnvName(env.name);
    setBaseUrl(env.baseUrl);
    setIsDefault(env.isDefault);
    setIsEnvModalOpen(true);
  };

  const handleSaveEnv = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!projectId) return;
    setSavingEnv(true);
    try {
      let saved: Environment;
      if (editingEnv) {
        saved = await environmentApi.updateEnvironment(editingEnv.id, {
          name: envName,
          baseUrl,
          isDefault,
          isActive: true,
        });
        showToast('Đã cập nhật môi trường', 'success');
      } else {
        saved = await environmentApi.createEnvironment(projectId, {
          name: envName,
          baseUrl,
          isDefault,
          isActive: true,
        });
        showToast('Đã tạo môi trường mới', 'success');
      }
      setIsEnvModalOpen(false);
      await loadEnvironments(saved.id);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không lưu được môi trường', 'error');
    } finally {
      setSavingEnv(false);
    }
  };

  const handleSetDefault = async (env: Environment) => {
    try {
      await environmentApi.updateEnvironment(env.id, {
        name: env.name,
        baseUrl: env.baseUrl,
        isDefault: true,
        isActive: env.isActive,
      });
      showToast(`Đã đặt "${env.name}" làm môi trường mặc định`, 'success');
      await loadEnvironments(env.id);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không đặt được mặc định', 'error');
    }
  };

  const handleDeleteEnv = async (env: Environment) => {
    if (!window.confirm(`Bạn có chắc muốn xóa môi trường "${env.name}" và các biến bên trong?`)) return;
    try {
      await environmentApi.deleteEnvironment(env.id);
      showToast('Đã xóa môi trường', 'success');
      await loadEnvironments();
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không xóa được môi trường', 'error');
    }
  };

  const openCreateVar = () => {
    setEditingVar(null);
    setVarKey('');
    setVarValue('');
    setVarSecret(false);
    setIsVarModalOpen(true);
  };

  const openEditVar = (v: EnvironmentVariable) => {
    setEditingVar(v);
    setVarKey(v.key);
    setVarValue(v.value);
    setVarSecret(v.isSecret);
    setIsVarModalOpen(true);
  };

  const handleSaveVar = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedEnv) return;
    setSavingVar(true);
    try {
      if (editingVar) {
        await environmentApi.updateVariable(editingVar.id, {
          key: varKey,
          value: varValue,
          isSecret: varSecret,
        });
        showToast('Đã cập nhật biến', 'success');
      } else {
        await environmentApi.createVariable(selectedEnv.id, {
          key: varKey,
          value: varValue,
          isSecret: varSecret,
        });
        showToast('Đã thêm biến mới', 'success');
      }
      setIsVarModalOpen(false);
      await loadVariables(selectedEnv.id, revealSecrets);
      await loadEnvironments(selectedEnv.id);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không lưu được biến', 'error');
    } finally {
      setSavingVar(false);
    }
  };

  const handleDeleteVar = async (v: EnvironmentVariable) => {
    if (!selectedEnv || !window.confirm(`Xóa biến "${v.key}"?`)) return;
    try {
      await environmentApi.deleteVariable(v.id);
      showToast('Đã xóa biến', 'success');
      await loadVariables(selectedEnv.id, revealSecrets);
      await loadEnvironments(selectedEnv.id);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không xóa được biến', 'error');
    }
  };

  if (loading) return <LoadingSpinner message="Đang tải danh sách môi trường..." />;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px' }}>
        <div>
          <h1 style={{ fontSize: '24px', fontWeight: 700 }}>Môi trường & Biến (Environments)</h1>
          <p style={{ color: 'var(--text-muted)', fontSize: '14px', marginTop: '4px' }}>
            Cấu hình địa chỉ Base URL (Development, Staging, Prod) và các biến dùng chung / biến bí mật (Secret).
          </p>
        </div>

        <button
          onClick={openCreateEnv}
          style={{
            display: 'flex',
            alignItems: 'center',
            gap: '8px',
            padding: '10px 16px',
            backgroundColor: 'var(--primary)',
            color: '#fff',
            borderRadius: 'var(--radius)',
            fontSize: '14px',
            fontWeight: 600,
          }}
        >
          <Plus size={18} />
          <span>Tạo môi trường</span>
        </button>
      </div>

      {environments.length === 0 ? (
        <EmptyState
          icon={Server}
          title="Chưa cấu hình môi trường nào"
          description="Hãy tạo môi trường Development hoặc Staging kèm Base URL để bắt đầu chạy kiểm thử."
          actionText="+ Tạo môi trường"
          onAction={openCreateEnv}
        />
      ) : (
        <div className="split-layout">
          {/* Environment list */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
            {environments.map((env) => {
              const isSelected = selectedEnv?.id === env.id;
              return (
                <div
                  key={env.id}
                  onClick={() => setSelectedEnv(env)}
                  style={{
                    backgroundColor: isSelected ? 'var(--bg-card-hover)' : 'var(--bg-card)',
                    border: `1px solid ${isSelected ? 'var(--primary)' : 'var(--border-color)'}`,
                    borderRadius: 'var(--radius-lg)',
                    padding: '16px',
                    cursor: 'pointer',
                    display: 'flex',
                    flexDirection: 'column',
                    gap: '10px',
                  }}
                >
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                      <Server size={16} color="var(--primary)" />
                      <span style={{ fontWeight: 600, fontSize: '15px' }}>{env.name}</span>
                      {env.isDefault && <Badge variant="success">Mặc định</Badge>}
                    </div>
                  </div>

                  <div style={{ fontSize: '12px', color: 'var(--text-muted)', wordBreak: 'break-all' }}>
                    <code>{env.baseUrl}</code>
                  </div>

                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', paddingTop: '8px', borderTop: '1px solid var(--border-subtle)' }}>
                    <span style={{ fontSize: '12px', color: 'var(--text-dim)' }}>
                      {env.totalVariables} biến
                    </span>
                    <div style={{ display: 'flex', gap: '6px' }} onClick={(e) => e.stopPropagation()}>
                      {!env.isDefault && (
                        <button
                          onClick={() => handleSetDefault(env)}
                          title="Đặt làm mặc định"
                          style={{ padding: '4px 8px', backgroundColor: 'rgba(245, 158, 11, 0.1)', color: '#fbbf24', borderRadius: '6px', fontSize: '11px', display: 'flex', alignItems: 'center', gap: '4px' }}
                        >
                          <Star size={12} /> Mặc định
                        </button>
                      )}
                      <button
                        onClick={() => openEditEnv(env)}
                        title="Sửa"
                        style={{ padding: '5px', backgroundColor: 'rgba(255,255,255,0.05)', color: 'var(--text-muted)', borderRadius: '6px' }}
                      >
                        <Edit3 size={14} />
                      </button>
                      <button
                        onClick={() => handleDeleteEnv(env)}
                        title="Xóa"
                        style={{ padding: '5px', backgroundColor: 'rgba(239,68,68,0.1)', color: '#f87171', borderRadius: '6px' }}
                      >
                        <Trash2 size={14} />
                      </button>
                    </div>
                  </div>
                </div>
              );
            })}
          </div>

          {/* Variables panel */}
          <div
            style={{
              backgroundColor: 'var(--bg-card)',
              border: '1px solid var(--border-color)',
              borderRadius: 'var(--radius-lg)',
              overflow: 'hidden',
              minWidth: 0,
            }}
          >
            <div
              style={{
                padding: '16px 20px',
                borderBottom: '1px solid var(--border-color)',
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                flexWrap: 'wrap',
                gap: '12px',
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                <KeyRound size={18} color="var(--primary)" />
                <div>
                  <h3 style={{ fontSize: '16px', fontWeight: 600 }}>
                    Danh sách biến — {selectedEnv?.name}
                  </h3>
                  <span style={{ fontSize: '12px', color: 'var(--text-dim)' }}>
                    Dùng cú pháp <code>{'{{ten_bien}}'}</code> trong URL, Header hoặc Body
                  </span>
                </div>
              </div>

              <div style={{ display: 'flex', gap: '10px', alignItems: 'center' }}>
                <button
                  onClick={() => setRevealSecrets(!revealSecrets)}
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: '6px',
                    padding: '7px 12px',
                    backgroundColor: 'rgba(255,255,255,0.06)',
                    color: 'var(--text-muted)',
                    borderRadius: 'var(--radius)',
                    fontSize: '13px',
                  }}
                >
                  {revealSecrets ? <EyeOff size={15} /> : <Eye size={15} />}
                  <span>{revealSecrets ? 'Ẩn giá trị bí mật' : 'Hiện giá trị bí mật'}</span>
                </button>

                <button
                  onClick={openCreateVar}
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: '6px',
                    padding: '7px 14px',
                    backgroundColor: 'var(--primary)',
                    color: '#fff',
                    borderRadius: 'var(--radius)',
                    fontSize: '13px',
                    fontWeight: 600,
                  }}
                >
                  <Plus size={15} />
                  <span>Thêm biến</span>
                </button>
              </div>
            </div>

            {varsLoading ? (
              <LoadingSpinner message="Đang tải danh sách biến..." />
            ) : variables.length === 0 ? (
              <div style={{ padding: '24px' }}>
                <EmptyState
                  icon={KeyRound}
                  title="Chưa có biến nào"
                  description="Thêm token xác thực (auth_token), API key hoặc tham số dùng chung cho môi trường này."
                  actionText="+ Thêm biến"
                  onAction={openCreateVar}
                />
              </div>
            ) : (() => {
              const q = varSearch.trim().toLowerCase();
              const filteredVars = variables.filter((v) =>
                !q || v.key.toLowerCase().includes(q) || (!v.isSecret && v.value.toLowerCase().includes(q))
              );
              const safePage = Math.min(varPage, Math.max(1, Math.ceil(filteredVars.length / varPageSize)));
              const pagedVars = filteredVars.slice((safePage - 1) * varPageSize, safePage * varPageSize);
              return (
                <>
                  {variables.length > 5 && (
                    <div style={{ padding: '10px 20px', borderBottom: '1px solid var(--border-subtle)' }}>
                      <div style={{ position: 'relative', maxWidth: '300px' }}>
                        <Search size={14} color="var(--text-dim)" style={{ position: 'absolute', left: '10px', top: '10px' }} />
                        <input
                          type="text"
                          placeholder="Tìm tên biến..."
                          value={varSearch}
                          onChange={(e) => {
                            setVarSearch(e.target.value);
                            setVarPage(1);
                          }}
                          style={{ paddingLeft: '30px', fontSize: '13px', paddingTop: '6px', paddingBottom: '6px' }}
                        />
                      </div>
                    </div>
                  )}
                  <div className="table-scroll">
                    <table>
                      <thead>
                        <tr>
                          <th>Tên biến (Key)</th>
                          <th>Giá trị (Value)</th>
                          <th>Loại</th>
                          <th style={{ textAlign: 'right' }}>Thao tác</th>
                        </tr>
                      </thead>
                      <tbody>
                        {pagedVars.map((v) => (
                          <tr key={v.id}>
                            <td>
                              <div style={{ display: 'inline-flex', alignItems: 'center', gap: '8px' }}>
                                <code style={{ color: '#93c5fd', fontWeight: 600 }}>{v.key}</code>
                                <button
                                  type="button"
                                  onClick={() => handleCopyPlaceholder(v)}
                                  title={`Copy {{${v.key}}}`}
                                  style={{
                                    display: 'inline-flex',
                                    alignItems: 'center',
                                    gap: '3px',
                                    padding: '2px 7px',
                                    borderRadius: '5px',
                                    backgroundColor: 'rgba(59,130,246,0.12)',
                                    color: copiedVarId === v.id ? '#34d399' : '#93c5fd',
                                    fontSize: '11px',
                                    fontFamily: 'monospace',
                                  }}
                                >
                                  {copiedVarId === v.id ? <Check size={11} /> : <Copy size={11} />}
                                  {`{{${v.key}}}`}
                                </button>
                              </div>
                            </td>
                            <td>
                              <code style={{ color: v.isSecret && !revealSecrets ? 'var(--text-dim)' : 'var(--text-main)' }}>
                                {v.value}
                              </code>
                            </td>
                            <td>
                              {v.isSecret ? (
                                <Badge variant="warning">
                                  <Lock size={11} /> Bí mật (Secret)
                                </Badge>
                              ) : (
                                <Badge variant="neutral">Thường</Badge>
                              )}
                            </td>
                            <td style={{ textAlign: 'right' }}>
                              <div style={{ display: 'inline-flex', gap: '6px' }}>
                                <button
                                  onClick={() => openEditVar(v)}
                                  title="Edit"
                                  style={{ padding: '5px', backgroundColor: 'rgba(255,255,255,0.05)', color: 'var(--text-muted)', borderRadius: '6px' }}
                                >
                                  <Edit3 size={14} />
                                </button>
                                <button
                                  onClick={() => handleDeleteVar(v)}
                                  title="Delete"
                                  style={{ padding: '5px', backgroundColor: 'rgba(239,68,68,0.1)', color: '#f87171', borderRadius: '6px' }}
                                >
                                  <Trash2 size={14} />
                                </button>
                              </div>
                            </td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                  <Pagination
                    currentPage={safePage}
                    totalItems={filteredVars.length}
                    pageSize={varPageSize}
                    onPageChange={setVarPage}
                    onPageSizeChange={setVarPageSize}
                    compact
                  />
                </>
              );
            })()}
          </div>
        </div>
      )}

      {/* Environment Modal */}
      <Modal
        isOpen={isEnvModalOpen}
        onClose={() => setIsEnvModalOpen(false)}
        title={editingEnv ? 'Chỉnh sửa môi trường' : 'Tạo môi trường mới'}
      >
        <form onSubmit={handleSaveEnv} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <div>
            <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
              Tên môi trường *
            </label>
            <input
              type="text"
              value={envName}
              onChange={(e) => setEnvName(e.target.value)}
              placeholder="Development / Staging / Production"
              required
            />
          </div>

          <div>
            <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
              Base URL *
            </label>
            <input
              type="url"
              value={baseUrl}
              onChange={(e) => setBaseUrl(e.target.value)}
              placeholder="http://sample-api:8088"
              required
            />
            <div style={{ display: 'flex', alignItems: 'center', gap: '6px', marginTop: '6px', flexWrap: 'wrap', fontSize: '11px', color: 'var(--text-dim)' }}>
              <span>Gợi ý nhanh (khi chạy bằng Docker):</span>
              <button
                type="button"
                onClick={() => setBaseUrl('http://sample-api:8088')}
                style={{ padding: '2px 7px', borderRadius: '4px', backgroundColor: 'rgba(59,130,246,0.15)', color: '#93c5fd', fontFamily: 'monospace', fontSize: '11px' }}
              >
                http://sample-api:8088
              </button>
            </div>
          </div>

          <label style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: '13px', color: 'var(--text-muted)', cursor: 'pointer' }}>
            <input
              type="checkbox"
              checked={isDefault}
              onChange={(e) => setIsDefault(e.target.checked)}
              style={{ width: 'auto' }}
            />
            <span>Đặt làm môi trường mặc định cho dự án này</span>
          </label>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '8px' }}>
            <button
              type="button"
              onClick={() => setIsEnvModalOpen(false)}
              style={{ padding: '8px 16px', backgroundColor: 'transparent', color: 'var(--text-muted)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius)' }}
            >
              Hủy
            </button>
            <button
              type="submit"
              disabled={savingEnv}
              style={{ padding: '8px 18px', backgroundColor: 'var(--primary)', color: '#fff', borderRadius: 'var(--radius)', fontWeight: 600 }}
            >
              {savingEnv ? 'Đang lưu...' : 'Lưu môi trường'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Variable Modal */}
      <Modal
        isOpen={isVarModalOpen}
        onClose={() => setIsVarModalOpen(false)}
        title={editingVar ? 'Chỉnh sửa biến' : 'Thêm biến môi trường'}
      >
        <form onSubmit={handleSaveVar} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <div>
            <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
              Tên biến (Key) *
            </label>
            <input
              type="text"
              value={varKey}
              onChange={(e) => setVarKey(e.target.value)}
              placeholder="vd: auth_token"
              required
            />
          </div>

          <div>
            <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
              Giá trị (Value) *
            </label>
            <input
              type={varSecret ? 'password' : 'text'}
              value={varValue}
              onChange={(e) => setVarValue(e.target.value)}
              placeholder={editingVar?.isSecret ? 'Nhập giá trị mới hoặc giữ nguyên ********' : 'Nhập giá trị của biến'}
              required
            />
          </div>

          <label style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: '13px', color: 'var(--text-muted)', cursor: 'pointer' }}>
            <input
              type="checkbox"
              checked={varSecret}
              onChange={(e) => setVarSecret(e.target.checked)}
              style={{ width: 'auto' }}
            />
            <span>Đánh dấu là Bí mật (Secret — tự động che ẩn giá trị trên giao diện &amp; lịch sử chạy)</span>
          </label>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '8px' }}>
            <button
              type="button"
              onClick={() => setIsVarModalOpen(false)}
              style={{ padding: '8px 16px', backgroundColor: 'transparent', color: 'var(--text-muted)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius)' }}
            >
              Hủy
            </button>
            <button
              type="submit"
              disabled={savingVar}
              style={{ padding: '8px 18px', backgroundColor: 'var(--primary)', color: '#fff', borderRadius: 'var(--radius)', fontWeight: 600 }}
            >
              {savingVar ? 'Đang lưu...' : 'Lưu biến'}
            </button>
          </div>
        </form>
      </Modal>
    </div>
  );
};
