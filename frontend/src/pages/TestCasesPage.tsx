import React, { useEffect, useMemo, useState } from 'react';
import { useParams } from 'react-router-dom';
import { FileCode2, Plus, Trash2, Search, Eye, GitBranch, Edit3, FolderPlus, Copy, CheckSquare, Square } from 'lucide-react';
import { testcaseApi } from '../api/testcaseApi';
import { explorerApi } from '../api/explorerApi';
import { suiteApi } from '../api/suiteApi';
import { ApiOperation, ApiSpec, TestCase, TestSuite } from '../types';
import { useToast } from '../context/ToastContext';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { EmptyState } from '../components/common/EmptyState';
import { Modal } from '../components/common/Modal';
import { Badge } from '../components/common/Badge';
import { Pagination } from '../components/common/Pagination';
import { TestCaseEditorModal, TestCaseFormPayload } from '../components/common/TestCaseEditorModal';
import { renderTestTypeBadge } from '../utils/formatters';

export const TestCasesPage: React.FC = () => {
  const { id: projectId } = useParams<{ id: string }>();
  const { showToast } = useToast();

  const [activeTab, setActiveTab] = useState<'cases' | 'explorer'>('cases');
  const [testCases, setTestCases] = useState<TestCase[]>([]);
  const [specs, setSpecs] = useState<ApiSpec[]>([]);
  const [operations, setOperations] = useState<ApiOperation[]>([]);
  const [suites, setSuites] = useState<TestSuite[]>([]);

  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState('');
  const [typeFilter, setTypeFilter] = useState('ALL');
  const [methodFilter, setMethodFilter] = useState('ALL');
  const [page, setPage] = useState(1);
  const [pageSize, setPageSize] = useState(15);

  // Explorer search & pagination
  const [opSearch, setOpSearch] = useState('');
  const [opPage, setOpPage] = useState(1);
  const [opPageSize, setOpPageSize] = useState(15);

  const [selectedCase, setSelectedCase] = useState<TestCase | null>(null);
  const [selectedOp, setSelectedOp] = useState<ApiOperation | null>(null);

  // Visual Create / Edit TestCase modal
  const [isCreateOpen, setIsCreateOpen] = useState(false);
  const [editingCase, setEditingCase] = useState<TestCase | null>(null);

  // Quick Add-to-Suite modal
  const [addToSuiteCase, setAddToSuiteCase] = useState<TestCase | null>(null);
  const [targetSuiteId, setTargetSuiteId] = useState('');
  const [addingToSuite, setAddingToSuite] = useState(false);

  // Bulk select & actions
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [bulkSuiteId, setBulkSuiteId] = useState('');
  const [bulkProcessing, setBulkProcessing] = useState(false);

  const loadData = async () => {
    if (!projectId) return;
    setLoading(true);
    try {
      const [cases, specList, opList, suiteList] = await Promise.all([
        testcaseApi.getTestCases(projectId),
        explorerApi.getSpecsByProject(projectId),
        explorerApi.getOperationsByProject(projectId),
        suiteApi.getSuites(projectId),
      ]);
      setTestCases(cases);
      setSpecs(specList);
      setOperations(opList);
      setSuites(suiteList);
      if (suiteList.length > 0 && !targetSuiteId) {
        setTargetSuiteId(suiteList[0].id);
      }
      if (suiteList.length > 0 && !bulkSuiteId) {
        setBulkSuiteId(suiteList[0].id);
      }
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không tải được danh sách Test Case và OpenAPI', 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, [projectId]);

  useEffect(() => {
    setPage(1);
  }, [search, typeFilter, methodFilter]);

  useEffect(() => {
    setOpPage(1);
  }, [opSearch]);

  const handleCreateTestCase = async (payload: TestCaseFormPayload) => {
    if (!projectId) return;
    await testcaseApi.createTestCase(projectId, {
      name: payload.name,
      testType: payload.testType,
      requestTemplate: payload.requestTemplate,
      assertionRules: payload.assertionRules,
      extractionRules: payload.extractionRules,
    });
    showToast('Đã tạo Test Case mới!', 'success');
    await loadData();
  };

  const handleUpdateTestCase = async (payload: TestCaseFormPayload) => {
    if (!editingCase) return;
    await testcaseApi.updateTestCase(editingCase.id, {
      name: payload.name,
      testType: payload.testType,
      isActive: payload.isActive,
      requestTemplate: payload.requestTemplate,
      assertionRules: payload.assertionRules,
      extractionRules: payload.extractionRules,
    });
    showToast('Đã cập nhật Test Case!', 'success');
    await loadData();
  };

  const handleDelete = async (id: string) => {
    if (!window.confirm('Bạn có chắc muốn xóa Test Case này?')) return;
    try {
      await testcaseApi.deleteTestCase(id);
      showToast('Đã xóa Test Case', 'success');
      setTestCases((prev) => prev.filter((tc) => tc.id !== id));
      setSelectedIds((prev) => prev.filter((sid) => sid !== id));
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không xóa được Test Case', 'error');
    }
  };

  const handleDuplicate = async (tc: TestCase) => {
    if (!projectId) return;
    try {
      await testcaseApi.createTestCase(projectId, {
        name: `${tc.name} (Copy)`,
        testType: tc.testType,
        requestTemplate: tc.requestTemplate,
        assertionRules: tc.assertionRules || [],
        extractionRules: tc.extractionRules || [],
      });
      showToast('Đã nhân bản Test Case!', 'success');
      await loadData();
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không thể nhân bản Test Case', 'error');
    }
  };

  const toggleSelectCase = (id: string) => {
    setSelectedIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  };

  const handleBulkAddToSuite = async () => {
    if (!bulkSuiteId || selectedIds.length === 0) return;
    setBulkProcessing(true);
    let added = 0;
    try {
      for (const id of selectedIds) {
        try {
          await suiteApi.addTestCaseToSuite(bulkSuiteId, id);
          added++;
        } catch {
          // skip if already in suite
        }
      }
      showToast(`Đã thêm ${added}/${selectedIds.length} Test Case vào Suite!`, 'success');
      setSelectedIds([]);
      await loadData();
    } finally {
      setBulkProcessing(false);
    }
  };

  const handleBulkDelete = async () => {
    if (selectedIds.length === 0) return;
    if (!window.confirm(`Xóa vĩnh viễn ${selectedIds.length} Test Case đã chọn?`)) return;
    setBulkProcessing(true);
    try {
      for (const id of selectedIds) {
        await testcaseApi.deleteTestCase(id);
      }
      showToast(`Đã xóa ${selectedIds.length} Test Case`, 'success');
      setSelectedIds([]);
      await loadData();
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Xóa hàng loạt thất bại', 'error');
    } finally {
      setBulkProcessing(false);
    }
  };

  const handleQuickAddToSuite = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!addToSuiteCase || !targetSuiteId) return;
    setAddingToSuite(true);
    try {
      await suiteApi.addTestCaseToSuite(targetSuiteId, addToSuiteCase.id);
      showToast('Đã gắn Test Case vào Test Suite!', 'success');
      setAddToSuiteCase(null);
      await loadData();
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Test case đã có trong suite này hoặc không thể thêm', 'error');
    } finally {
      setAddingToSuite(false);
    }
  };

  const filteredCases = useMemo(() => {
    const q = search.trim().toLowerCase();
    return testCases.filter((tc) => {
      const matchesType = typeFilter === 'ALL' || (tc.testType || '').toUpperCase() === typeFilter;
      const m = (tc.requestTemplate?.method || 'GET').toUpperCase();
      const matchesMethod = methodFilter === 'ALL' || m === methodFilter;
      const matchesSearch =
        !q ||
        tc.name.toLowerCase().includes(q) ||
        (tc.requestTemplate?.path || '').toLowerCase().includes(q) ||
        m.toLowerCase().includes(q);
      return matchesSearch && matchesType && matchesMethod;
    });
  }, [testCases, search, typeFilter, methodFilter]);

  const paginatedCases = useMemo(() => {
    const start = (page - 1) * pageSize;
    return filteredCases.slice(start, start + pageSize);
  }, [filteredCases, page, pageSize]);

  const filteredOperations = useMemo(() => {
    const q = opSearch.trim().toLowerCase();
    if (!q) return operations;
    return operations.filter(
      (op) =>
        op.path.toLowerCase().includes(q) ||
        op.method.toLowerCase().includes(q) ||
        (op.operationId || '').toLowerCase().includes(q) ||
        (op.summary || '').toLowerCase().includes(q)
    );
  }, [operations, opSearch]);

  const paginatedOperations = useMemo(() => {
    const start = (opPage - 1) * opPageSize;
    return filteredOperations.slice(start, start + opPageSize);
  }, [filteredOperations, opPage, opPageSize]);

  if (loading) return <LoadingSpinner message="Đang tải kho Test Case và OpenAPI..." />;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px' }}>
        <div>
          <h1 style={{ fontSize: '24px', fontWeight: 700 }}>Kho Ca kiểm thử (Test Cases) &amp; OpenAPI</h1>
          <p style={{ color: 'var(--text-muted)', fontSize: '14px', marginTop: '4px' }}>
            Quản lý toàn bộ Test Case với trình chỉnh sửa trực quan, tìm kiếm, lọc nhanh và phân trang.
          </p>
        </div>

        <button
          onClick={() => setIsCreateOpen(true)}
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
          <span>Tạo Test Case mới</span>
        </button>
      </div>

      {/* Tabs */}
      <div style={{ display: 'flex', gap: '8px', borderBottom: '1px solid var(--border-color)', paddingBottom: '10px' }}>
        <button
          onClick={() => setActiveTab('cases')}
          style={{
            display: 'flex',
            alignItems: 'center',
            gap: '6px',
            padding: '8px 16px',
            borderRadius: 'var(--radius)',
            backgroundColor: activeTab === 'cases' ? 'var(--primary)' : 'transparent',
            color: activeTab === 'cases' ? '#fff' : 'var(--text-muted)',
            fontWeight: 600,
            fontSize: '13px',
          }}
        >
          <FileCode2 size={16} />
          <span>Test Cases ({testCases.length})</span>
        </button>
        <button
          onClick={() => setActiveTab('explorer')}
          style={{
            display: 'flex',
            alignItems: 'center',
            gap: '6px',
            padding: '8px 16px',
            borderRadius: 'var(--radius)',
            backgroundColor: activeTab === 'explorer' ? 'var(--primary)' : 'transparent',
            color: activeTab === 'explorer' ? '#fff' : 'var(--text-muted)',
            fontWeight: 600,
            fontSize: '13px',
          }}
        >
          <GitBranch size={16} />
          <span>Danh sách Endpoint OpenAPI ({operations.length} endpoints)</span>
        </button>
      </div>

      {activeTab === 'cases' ? (
        <>
          <div style={{ display: 'flex', gap: '12px', flexWrap: 'wrap' }}>
            <div style={{ position: 'relative', flex: '1 1 240px', maxWidth: '380px' }}>
              <Search size={16} color="var(--text-dim)" style={{ position: 'absolute', left: '12px', top: '11px' }} />
              <input
                type="text"
                placeholder="Tìm theo tên test case hoặc endpoint..."
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                style={{ paddingLeft: '36px' }}
              />
            </div>

            <select value={typeFilter} onChange={(e) => setTypeFilter(e.target.value)} style={{ width: '185px' }}>
              <option value="ALL">Tất cả loại</option>
              <option value="VALID">VALID</option>
              <option value="BOUNDARY">BOUNDARY</option>
              <option value="NEGATIVE">NEGATIVE</option>
              <option value="MISSING_REQUIRED">MISSING_REQUIRED</option>
              <option value="TYPE_ERROR">TYPE_ERROR</option>
              <option value="AUTH">AUTH</option>
            </select>

            <select value={methodFilter} onChange={(e) => setMethodFilter(e.target.value)} style={{ width: '140px' }}>
              <option value="ALL">Tất cả Method</option>
              <option value="GET">GET</option>
              <option value="POST">POST</option>
              <option value="PUT">PUT</option>
              <option value="DELETE">DELETE</option>
              <option value="PATCH">PATCH</option>
            </select>
          </div>

          {selectedIds.length > 0 && (
            <div
              style={{
                padding: '10px 16px',
                borderRadius: 'var(--radius)',
                backgroundColor: 'rgba(59, 130, 246, 0.14)',
                border: '1px solid rgba(59, 130, 246, 0.38)',
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                flexWrap: 'wrap',
                gap: '10px',
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: '10px', fontSize: '13px' }}>
                <strong>Đã chọn {selectedIds.length} Test Case</strong>
                <button
                  type="button"
                  onClick={() => setSelectedIds([])}
                  style={{ background: 'transparent', color: 'var(--text-muted)', fontSize: '12px', textDecoration: 'underline' }}
                >
                  Bỏ chọn
                </button>
              </div>
              <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                {suites.length > 0 && (
                  <>
                    <select
                      value={bulkSuiteId}
                      onChange={(e) => setBulkSuiteId(e.target.value)}
                      style={{ width: '210px', fontSize: '12px', padding: '5px 8px' }}
                    >
                      {suites.map((s) => (
                        <option key={s.id} value={s.id}>{s.name}</option>
                      ))}
                    </select>
                    <button
                      type="button"
                      disabled={bulkProcessing}
                      onClick={handleBulkAddToSuite}
                      style={{ padding: '6px 12px', borderRadius: '6px', backgroundColor: 'var(--success)', color: '#fff', fontSize: '12px', fontWeight: 600, display: 'inline-flex', alignItems: 'center', gap: '5px' }}
                    >
                      <FolderPlus size={13} /> Thêm vào Suite
                    </button>
                  </>
                )}
                <button
                  type="button"
                  disabled={bulkProcessing}
                  onClick={handleBulkDelete}
                  style={{ padding: '6px 12px', borderRadius: '6px', backgroundColor: 'rgba(239,68,68,0.18)', color: '#fca5a5', fontSize: '12px', fontWeight: 600, display: 'inline-flex', alignItems: 'center', gap: '5px' }}
                >
                  <Trash2 size={13} /> Xóa mục đã chọn
                </button>
              </div>
            </div>
          )}

          {filteredCases.length === 0 ? (
            <EmptyState
              icon={FileCode2}
              title="Chưa tìm thấy Test Case nào"
              description="Hãy nạp đặc tả OpenAPI ở mục Đặc tả API (Specs) để sinh tự động, hoặc bấm Tạo Test Case mới."
              actionText="+ Tạo Test Case mới"
              onAction={() => setIsCreateOpen(true)}
            />
          ) : (
            <div
              style={{
                backgroundColor: 'var(--bg-card)',
                border: '1px solid var(--border-color)',
                borderRadius: 'var(--radius-lg)',
                overflow: 'hidden',
              }}
            >
              <div className="table-scroll">
                <table>
                  <thead>
                    <tr>
                      <th style={{ width: '38px' }}>
                        <button
                          type="button"
                          onClick={() => {
                            const pageIds = paginatedCases.map((c) => c.id);
                            const allChecked = pageIds.length > 0 && pageIds.every((id) => selectedIds.includes(id));
                            if (allChecked) {
                              setSelectedIds((prev) => prev.filter((id) => !pageIds.includes(id)));
                            } else {
                              setSelectedIds((prev) => Array.from(new Set([...prev, ...pageIds])));
                            }
                          }}
                          style={{ background: 'transparent', display: 'flex', alignItems: 'center', color: 'var(--text-muted)' }}
                          title="Chọn tất cả trang này"
                        >
                          {paginatedCases.length > 0 && paginatedCases.every((c) => selectedIds.includes(c.id)) ? (
                            <CheckSquare size={15} color="var(--primary)" />
                          ) : (
                            <Square size={15} />
                          )}
                        </button>
                      </th>
                      <th>Tên Test Case</th>
                      <th>Loại</th>
                      <th>Trạng thái</th>
                      <th>Endpoint</th>
                      <th>Assertion</th>
                      <th style={{ textAlign: 'right' }}>Thao tác</th>
                    </tr>
                  </thead>
                  <tbody>
                    {paginatedCases.map((tc) => {
                      const isChecked = selectedIds.includes(tc.id);
                      return (
                      <tr key={tc.id} style={{ opacity: tc.isActive === false ? 0.55 : 1, backgroundColor: isChecked ? 'rgba(59,130,246,0.08)' : undefined }}>
                        <td>
                          <button
                            type="button"
                            onClick={() => toggleSelectCase(tc.id)}
                            style={{ background: 'transparent', display: 'flex', alignItems: 'center', color: isChecked ? 'var(--primary)' : 'var(--text-dim)' }}
                          >
                            {isChecked ? <CheckSquare size={15} /> : <Square size={15} />}
                          </button>
                        </td>
                        <td style={{ fontWeight: 500 }}>{tc.name}</td>
                        <td>{renderTestTypeBadge(tc.testType)}</td>
                        <td>
                          <Badge variant={tc.isActive === false ? 'neutral' : 'success'}>
                            {tc.isActive === false ? 'Tắt' : 'Bật'}
                          </Badge>
                        </td>
                        <td>
                          <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                            <Badge method={tc.requestTemplate?.method || 'GET'}>
                              {tc.requestTemplate?.method || 'GET'}
                            </Badge>
                            <code style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                              {tc.requestTemplate?.path || '/'}
                            </code>
                          </div>
                        </td>
                        <td style={{ color: 'var(--text-dim)', fontSize: '13px' }}>
                          {Array.isArray(tc.assertionRules) ? tc.assertionRules.length : 0} rules
                        </td>
                        <td style={{ textAlign: 'right' }}>
                          <div style={{ display: 'inline-flex', gap: '5px' }}>
                            {suites.length > 0 && (
                              <button
                                onClick={() => setAddToSuiteCase(tc)}
                                title="Thêm nhanh vào Test Suite"
                                style={{ padding: '5px 8px', backgroundColor: 'rgba(16,185,129,0.14)', color: '#34d399', borderRadius: '6px', display: 'inline-flex', alignItems: 'center', gap: '4px', fontSize: '12px' }}
                              >
                                <FolderPlus size={13} /> Suite
                              </button>
                            )}
                            <button
                              onClick={() => handleDuplicate(tc)}
                              title="Nhân bản Test Case (Duplicate)"
                              style={{ padding: '5px 7px', backgroundColor: 'rgba(255,255,255,0.06)', color: 'var(--text-muted)', borderRadius: '6px', display: 'inline-flex', alignItems: 'center' }}
                            >
                              <Copy size={13} />
                            </button>
                            <button
                              onClick={() => setSelectedCase(tc)}
                              title="Xem chi tiết"
                              style={{ padding: '5px 8px', backgroundColor: 'rgba(255,255,255,0.06)', color: 'var(--text-muted)', borderRadius: '6px', display: 'inline-flex', alignItems: 'center', gap: '4px', fontSize: '12px' }}
                            >
                              <Eye size={14} /> Xem
                            </button>
                            <button
                              onClick={() => setEditingCase(tc)}
                              title="Chỉnh sửa"
                              style={{ padding: '5px 8px', backgroundColor: 'rgba(59,130,246,0.14)', color: '#93c5fd', borderRadius: '6px', display: 'inline-flex', alignItems: 'center', gap: '4px', fontSize: '12px' }}
                            >
                              <Edit3 size={14} /> Sửa
                            </button>
                            <button
                              onClick={() => handleDelete(tc.id)}
                              title="Xóa"
                              style={{ padding: '5px', backgroundColor: 'rgba(239,68,68,0.1)', color: '#f87171', borderRadius: '6px' }}
                            >
                              <Trash2 size={14} />
                            </button>
                          </div>
                        </td>
                      </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
              <Pagination
                currentPage={page}
                totalItems={filteredCases.length}
                pageSize={pageSize}
                onPageChange={setPage}
                onPageSizeChange={setPageSize}
              />
            </div>
          )}
        </>
      ) : (
        /* OpenAPI Explorer Tab */
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          {specs.length === 0 && operations.length === 0 ? (
            <EmptyState
              icon={GitBranch}
              title="Chưa nạp đặc tả OpenAPI nào"
              description="Sau khi nạp tệp OpenAPI (JSON/YAML) ở mục Đặc tả API (Specs), danh sách endpoint và schema sẽ hiển thị tại đây."
            />
          ) : (
            <div className="split-layout">
              <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
                <h4 style={{ fontSize: '13px', textTransform: 'uppercase', color: 'var(--text-dim)', letterSpacing: '0.05em' }}>
                  Đặc tả đã nạp ({specs.length})
                </h4>
                {specs.map((spec) => (
                  <div
                    key={spec.id}
                    style={{
                      backgroundColor: 'var(--bg-card)',
                      border: '1px solid var(--border-color)',
                      borderRadius: 'var(--radius)',
                      padding: '14px',
                    }}
                  >
                    <div style={{ fontWeight: 600, fontSize: '14px' }}>{spec.title}</div>
                    <div style={{ display: 'flex', gap: '8px', marginTop: '6px', fontSize: '12px', color: 'var(--text-muted)' }}>
                      <Badge variant="info">{spec.format}</Badge>
                      <span>v{spec.version || '1.0'}</span>
                      <span>• {spec.operationCount} ops</span>
                    </div>
                  </div>
                ))}
              </div>

              <div
                style={{
                  backgroundColor: 'var(--bg-card)',
                  border: '1px solid var(--border-color)',
                  borderRadius: 'var(--radius-lg)',
                  overflow: 'hidden',
                  minWidth: 0,
                }}
              >
                <div style={{ padding: '12px 16px', borderBottom: '1px solid var(--border-subtle)' }}>
                  <div style={{ position: 'relative', maxWidth: '340px' }}>
                    <Search size={14} color="var(--text-dim)" style={{ position: 'absolute', left: '10px', top: '10px' }} />
                    <input
                      type="text"
                      placeholder="Tìm endpoint, method hoặc summary..."
                      value={opSearch}
                      onChange={(e) => setOpSearch(e.target.value)}
                      style={{ paddingLeft: '32px', fontSize: '13px', paddingTop: '6px', paddingBottom: '6px' }}
                    />
                  </div>
                </div>
                <div className="table-scroll">
                  <table>
                    <thead>
                      <tr>
                        <th>Method</th>
                        <th>Đường dẫn (Path)</th>
                        <th>Operation ID</th>
                        <th>Mô tả</th>
                        <th style={{ textAlign: 'right' }}>Schema</th>
                      </tr>
                    </thead>
                    <tbody>
                      {paginatedOperations.map((op) => (
                        <tr key={op.id}>
                          <td><Badge method={op.method}>{op.method}</Badge></td>
                          <td><code>{op.path}</code></td>
                          <td style={{ color: 'var(--text-muted)', fontSize: '13px' }}>{op.operationId || '—'}</td>
                          <td style={{ color: 'var(--text-muted)', fontSize: '13px' }}>{op.summary || '—'}</td>
                          <td style={{ textAlign: 'right' }}>
                            <button
                              onClick={() => setSelectedOp(op)}
                              style={{ padding: '4px 10px', backgroundColor: 'rgba(255,255,255,0.06)', color: 'var(--text-muted)', borderRadius: '6px', fontSize: '12px' }}
                            >
                              Xem Schema
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                <Pagination
                  currentPage={opPage}
                  totalItems={filteredOperations.length}
                  pageSize={opPageSize}
                  onPageChange={setOpPage}
                  onPageSizeChange={setOpPageSize}
                />
              </div>
            </div>
          )}
        </div>
      )}

      {/* TestCase Detail Modal */}
      <Modal isOpen={!!selectedCase} onClose={() => setSelectedCase(null)} title={selectedCase?.name || 'Test Case'} maxWidth="720px">
        {selectedCase && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '10px' }}>
              <div style={{ display: 'flex', gap: '10px', alignItems: 'center' }}>
                {renderTestTypeBadge(selectedCase.testType)}
                <Badge method={selectedCase.requestTemplate?.method || 'GET'}>
                  {selectedCase.requestTemplate?.method}
                </Badge>
                <code>{selectedCase.requestTemplate?.path}</code>
              </div>
              <button
                onClick={() => {
                  const target = selectedCase;
                  setSelectedCase(null);
                  setEditingCase(target);
                }}
                style={{ padding: '6px 12px', backgroundColor: 'var(--primary)', color: '#fff', borderRadius: '6px', fontSize: '12px', fontWeight: 600, display: 'inline-flex', alignItems: 'center', gap: '5px' }}
              >
                <Edit3 size={13} /> Sửa
              </button>
            </div>

            <div>
              <h4 style={{ fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Request Template</h4>
              <pre>{JSON.stringify(selectedCase.requestTemplate, null, 2)}</pre>
            </div>

            <div>
              <h4 style={{ fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Assertion Rules</h4>
              <pre>{JSON.stringify(selectedCase.assertionRules, null, 2)}</pre>
            </div>

            {selectedCase.extractionRules && selectedCase.extractionRules.length > 0 && (
              <div>
                <h4 style={{ fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Extraction Rules (Chaining)</h4>
                <pre>{JSON.stringify(selectedCase.extractionRules, null, 2)}</pre>
              </div>
            )}
          </div>
        )}
      </Modal>

      {/* Quick Add-to-Suite Modal */}
      <Modal
        isOpen={!!addToSuiteCase}
        onClose={() => setAddToSuiteCase(null)}
        title="Thêm Test Case vào Test Suite"
        maxWidth="480px"
      >
        <form onSubmit={handleQuickAddToSuite} style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
          <div style={{ fontSize: '13px', color: 'var(--text-muted)' }}>
            Test Case: <strong style={{ color: 'var(--text-main)' }}>{addToSuiteCase?.name}</strong>
          </div>
          <div>
            <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '6px' }}>
              Chọn Test Suite đích
            </label>
            <select value={targetSuiteId} onChange={(e) => setTargetSuiteId(e.target.value)} required>
              {suites.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.name} ({s.testCaseCount} cases)
                </option>
              ))}
            </select>
          </div>
          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
            <button
              type="button"
              onClick={() => setAddToSuiteCase(null)}
              style={{ padding: '8px 14px', backgroundColor: 'transparent', color: 'var(--text-muted)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius)' }}
            >
              Hủy
            </button>
            <button
              type="submit"
              disabled={addingToSuite}
              style={{ padding: '8px 16px', backgroundColor: 'var(--primary)', color: '#fff', borderRadius: 'var(--radius)', fontWeight: 600 }}
            >
              {addingToSuite ? 'Đang thêm...' : 'Thêm vào Suite'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Operation Schema Modal */}
      <Modal isOpen={!!selectedOp} onClose={() => setSelectedOp(null)} title={`${selectedOp?.method} ${selectedOp?.path}`} maxWidth="720px">
        {selectedOp && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
            <div>
              <h4 style={{ fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Parameters</h4>
              <pre>{JSON.stringify(selectedOp.parameters || [], null, 2)}</pre>
            </div>
            <div>
              <h4 style={{ fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Request Schema</h4>
              <pre>{JSON.stringify(selectedOp.requestSchema || {}, null, 2)}</pre>
            </div>
            <div>
              <h4 style={{ fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Responses Schema</h4>
              <pre>{JSON.stringify(selectedOp.responsesSchema || {}, null, 2)}</pre>
            </div>
          </div>
        )}
      </Modal>

      {/* Dual-mode Visual/JSON Create & Edit Modals */}
      <TestCaseEditorModal
        isOpen={isCreateOpen}
        onClose={() => setIsCreateOpen(false)}
        onSubmit={handleCreateTestCase}
      />

      <TestCaseEditorModal
        isOpen={!!editingCase}
        onClose={() => setEditingCase(null)}
        initialCase={editingCase}
        onSubmit={handleUpdateTestCase}
      />
    </div>
  );
};
