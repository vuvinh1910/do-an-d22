import React, { useEffect, useMemo, useState } from 'react';
import { useParams } from 'react-router-dom';
import {
  Plus,
  FolderKanban,
  PlayCircle,
  Trash2,
  Edit3,
  Link2,
  Unlink,
  GitBranch,
  Search,
  Eye,
  ArrowRight,
  Sparkles,
  CheckSquare,
  Square,
  Layers,
} from 'lucide-react';
import { suiteApi } from '../api/suiteApi';
import { testcaseApi } from '../api/testcaseApi';
import { explorerApi } from '../api/explorerApi';
import { TestCase, TestSuite } from '../types';
import { useToast } from '../context/ToastContext';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { EmptyState } from '../components/common/EmptyState';
import { Modal } from '../components/common/Modal';
import { Badge } from '../components/common/Badge';
import { RunModal } from '../components/common/RunModal';
import { Pagination } from '../components/common/Pagination';
import { TestCaseEditorModal, TestCaseFormPayload } from '../components/common/TestCaseEditorModal';
import { renderTestTypeBadge } from '../utils/formatters';
import { analyzeSuiteChains, extractPathParamNames } from '../utils/chainUtils';

type BindLocationType = 'pathParams' | 'queryParams' | 'headers' | 'body' | 'custom';

export const TestSuitesPage: React.FC = () => {
  const { id: projectId } = useParams<{ id: string }>();
  const { showToast } = useToast();

  const [suites, setSuites] = useState<TestSuite[]>([]);
  const [selectedSuite, setSelectedSuite] = useState<TestSuite | null>(null);
  const [suiteCases, setSuiteCases] = useState<TestCase[]>([]);
  const [allProjectCases, setAllProjectCases] = useState<TestCase[]>([]);

  const [loading, setLoading] = useState(true);
  const [casesLoading, setCasesLoading] = useState(false);

  // Sidebar suite search
  const [suiteSearch, setSuiteSearch] = useState('');

  // Suite cases search, filter, pagination
  const [caseSearch, setCaseSearch] = useState('');
  const [caseTypeFilter, setCaseTypeFilter] = useState('ALL');
  const [casePage, setCasePage] = useState(1);
  const [casePageSize, setCasePageSize] = useState(10);

  // Chain visual highlighting
  const [highlightedVar, setHighlightedVar] = useState<string | null>(null);
  const [showChainFlow, setShowChainFlow] = useState(true);

  // Suite modal
  const [isSuiteModalOpen, setIsSuiteModalOpen] = useState(false);
  const [editingSuite, setEditingSuite] = useState<TestSuite | null>(null);
  const [name, setName] = useState('');
  const [description, setDescription] = useState('');
  const [saving, setSaving] = useState(false);

  // Add Existing TestCases (multi-select searchable + paginated)
  const [isAddCaseModalOpen, setIsAddCaseModalOpen] = useState(false);
  const [pickerSearch, setPickerSearch] = useState('');
  const [pickerType, setPickerType] = useState('ALL');
  const [pickerMethod, setPickerMethod] = useState('ALL');
  const [pickerPage, setPickerPage] = useState(1);
  const [selectedIdsToAdd, setSelectedIdsToAdd] = useState<string[]>([]);
  const [addingCases, setAddingCases] = useState(false);

  // Inline Create / Edit / View TestCase right inside Suite
  const [isCreateInlineOpen, setIsCreateInlineOpen] = useState(false);
  const [editingCase, setEditingCase] = useState<TestCase | null>(null);
  const [viewingCase, setViewingCase] = useState<TestCase | null>(null);

  // Run modal
  const [runModalSuiteId, setRunModalSuiteId] = useState<string | null>(null);

  // Friendly Chain Steps modal
  const [isChainModalOpen, setIsChainModalOpen] = useState(false);
  const [chainSourceId, setChainSourceId] = useState('');
  const [chainTargetId, setChainTargetId] = useState('');
  const [chainVarName, setChainVarName] = useState('createdId');
  const [chainSourceType, setChainSourceType] = useState<'BODY' | 'HEADER'>('BODY');
  const [chainJsonPath, setChainJsonPath] = useState('$.id');
  const [chainHeaderName, setChainHeaderName] = useState('X-Session-Token');
  const [bindLocationType, setBindLocationType] = useState<BindLocationType>('pathParams');
  const [bindFieldName, setBindFieldName] = useState('id');
  const [customBindPointer, setCustomBindPointer] = useState('/pathParams/id');
  const [chaining, setChaining] = useState(false);

  const loadSuites = async (selectId?: string) => {
    if (!projectId) return;
    setLoading(true);
    try {
      const [suiteList, projectCases] = await Promise.all([
        suiteApi.getSuites(projectId),
        testcaseApi.getTestCases(projectId),
      ]);
      setSuites(suiteList);
      setAllProjectCases(projectCases);
      const target = suiteList.find((s) => s.id === (selectId || selectedSuite?.id)) || suiteList[0] || null;
      setSelectedSuite(target);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không tải được danh sách Test Suite', 'error');
    } finally {
      setLoading(false);
    }
  };

  const loadSuiteCases = async (suiteId: string) => {
    setCasesLoading(true);
    try {
      const list = await suiteApi.getTestCasesInSuite(suiteId);
      setSuiteCases(list);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không tải được Test Case trong Suite', 'error');
    } finally {
      setCasesLoading(false);
    }
  };

  useEffect(() => {
    loadSuites();
  }, [projectId]);

  useEffect(() => {
    setCasePage(1);
    setHighlightedVar(null);
    if (selectedSuite) {
      loadSuiteCases(selectedSuite.id);
    } else {
      setSuiteCases([]);
    }
  }, [selectedSuite?.id]);

  // Chain analysis across the entire selected suite
  const chainAnalysis = useMemo(() => analyzeSuiteChains(suiteCases), [suiteCases]);

  // Filtered suites for sidebar
  const filteredSuites = useMemo(() => {
    const q = suiteSearch.trim().toLowerCase();
    if (!q) return suites;
    return suites.filter(
      (s) => s.name.toLowerCase().includes(q) || (s.description || '').toLowerCase().includes(q)
    );
  }, [suites, suiteSearch]);

  // Filtered & paginated cases inside the selected suite
  const filteredSuiteCases = useMemo(() => {
    const q = caseSearch.trim().toLowerCase();
    return suiteCases.map((tc, index) => ({ tc, stepNum: index + 1 })).filter(({ tc }) => {
      if (caseTypeFilter !== 'ALL' && (tc.testType || '').toUpperCase() !== caseTypeFilter) return false;
      if (!q) return true;
      return (
        tc.name.toLowerCase().includes(q) ||
        (tc.requestTemplate?.path || '').toLowerCase().includes(q) ||
        (tc.requestTemplate?.method || '').toLowerCase().includes(q)
      );
    });
  }, [suiteCases, caseSearch, caseTypeFilter]);

  useEffect(() => {
    setCasePage(1);
  }, [caseSearch, caseTypeFilter]);

  const paginatedSuiteCases = useMemo(() => {
    const start = (casePage - 1) * casePageSize;
    return filteredSuiteCases.slice(start, start + casePageSize);
  }, [filteredSuiteCases, casePage, casePageSize]);

  // Picker available cases (with search + type + method + pagination)
  const availableCasesToAdd = useMemo(() => {
    const inSuite = new Set(suiteCases.map((sc) => sc.id));
    return allProjectCases.filter((tc) => !inSuite.has(tc.id));
  }, [allProjectCases, suiteCases]);

  const filteredPickerCases = useMemo(() => {
    const q = pickerSearch.trim().toLowerCase();
    return availableCasesToAdd.filter((tc) => {
      if (pickerType !== 'ALL' && (tc.testType || '').toUpperCase() !== pickerType) return false;
      const m = (tc.requestTemplate?.method || 'GET').toUpperCase();
      if (pickerMethod !== 'ALL' && m !== pickerMethod) return false;
      if (!q) return true;
      return (
        tc.name.toLowerCase().includes(q) ||
        (tc.requestTemplate?.path || '').toLowerCase().includes(q) ||
        m.toLowerCase().includes(q)
      );
    });
  }, [availableCasesToAdd, pickerSearch, pickerType, pickerMethod]);

  const pickerPageSize = 10;
  useEffect(() => {
    setPickerPage(1);
  }, [pickerSearch, pickerType, pickerMethod]);

  const paginatedPickerCases = useMemo(() => {
    const start = (pickerPage - 1) * pickerPageSize;
    return filteredPickerCases.slice(start, start + pickerPageSize);
  }, [filteredPickerCases, pickerPage]);

  // Suite CRUD
  const openCreateSuite = () => {
    setEditingSuite(null);
    setName('');
    setDescription('');
    setIsSuiteModalOpen(true);
  };

  const openEditSuite = (s: TestSuite) => {
    setEditingSuite(s);
    setName(s.name);
    setDescription(s.description || '');
    setIsSuiteModalOpen(true);
  };

  const handleSaveSuite = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!projectId) return;
    setSaving(true);
    try {
      let saved: TestSuite;
      if (editingSuite) {
        saved = await suiteApi.updateSuite(editingSuite.id, { name, description });
        showToast('Đã cập nhật Test Suite', 'success');
      } else {
        saved = await suiteApi.createSuite(projectId, { name, description });
        showToast('Đã tạo Test Suite mới', 'success');
      }
      setIsSuiteModalOpen(false);
      await loadSuites(saved.id);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không lưu được Test Suite', 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleDeleteSuite = async (s: TestSuite) => {
    if (!window.confirm(`Xóa bộ kiểm thử "${s.name}"?`)) return;
    try {
      await suiteApi.deleteSuite(s.id);
      showToast('Đã xóa Test Suite', 'success');
      await loadSuites();
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Không xóa được Suite', 'error');
    }
  };

  // Multi-select Add Cases to Suite
  const openAddCaseModal = () => {
    setPickerSearch('');
    setPickerType('ALL');
    setPickerMethod('ALL');
    setPickerPage(1);
    setSelectedIdsToAdd([]);
    setIsAddCaseModalOpen(true);
  };

  const toggleSelectCase = (id: string) => {
    setSelectedIdsToAdd((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id]
    );
  };

  const toggleSelectAllOnPage = () => {
    const pageIds = paginatedPickerCases.map((c) => c.id);
    const allSelected = pageIds.length > 0 && pageIds.every((id) => selectedIdsToAdd.includes(id));
    if (allSelected) {
      setSelectedIdsToAdd((prev) => prev.filter((id) => !pageIds.includes(id)));
    } else {
      setSelectedIdsToAdd((prev) => Array.from(new Set([...prev, ...pageIds])));
    }
  };

  const handleBulkAddCases = async () => {
    if (!selectedSuite || selectedIdsToAdd.length === 0) return;
    setAddingCases(true);
    try {
      let nextOrder = suiteCases.length + 1;
      for (const id of selectedIdsToAdd) {
        await suiteApi.addTestCaseToSuite(selectedSuite.id, id, nextOrder++);
      }
      showToast(`Đã thêm ${selectedIdsToAdd.length} test case vào suite!`, 'success');
      setIsAddCaseModalOpen(false);
      setSelectedIdsToAdd([]);
      await loadSuiteCases(selectedSuite.id);
      await loadSuites(selectedSuite.id);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to add selected test cases', 'error');
    } finally {
      setAddingCases(false);
    }
  };

  // Create NEW Test Case inline & immediately attach to current Suite
  const handleCreateInlineCase = async (payload: TestCaseFormPayload) => {
    if (!projectId || !selectedSuite) return;
    const created = await testcaseApi.createTestCase(projectId, {
      name: payload.name,
      testType: payload.testType,
      requestTemplate: payload.requestTemplate,
      assertionRules: payload.assertionRules,
      extractionRules: payload.extractionRules,
    });
    await suiteApi.addTestCaseToSuite(selectedSuite.id, created.id, suiteCases.length + 1);
    showToast('Đã tạo Test Case mới và thêm thẳng vào Suite!', 'success');
    await loadSuiteCases(selectedSuite.id);
    await loadSuites(selectedSuite.id);
  };

  // Edit Test Case right inside Suite
  const handleUpdateInlineCase = async (payload: TestCaseFormPayload) => {
    if (!editingCase || !selectedSuite) return;
    await testcaseApi.updateTestCase(editingCase.id, {
      name: payload.name,
      testType: payload.testType,
      isActive: payload.isActive,
      requestTemplate: payload.requestTemplate,
      assertionRules: payload.assertionRules,
      extractionRules: payload.extractionRules,
    });
    showToast('Đã cập nhật Test Case!', 'success');
    await loadSuiteCases(selectedSuite.id);
    await loadSuites(selectedSuite.id);
  };

  const handleRemoveCase = async (testCaseId: string) => {
    if (!selectedSuite) return;
    try {
      await suiteApi.removeTestCaseFromSuite(selectedSuite.id, testCaseId);
      showToast('Đã gỡ Test Case khỏi suite', 'success');
      await loadSuiteCases(selectedSuite.id);
      await loadSuites(selectedSuite.id);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to remove test case', 'error');
    }
  };

  // Friendly Chain Steps helper
  const syncTargetBindDefaults = (targetId: string) => {
    const targetCase = suiteCases.find((tc) => tc.id === targetId);
    const params = extractPathParamNames(targetCase?.requestTemplate?.path || '');
    if (params.length > 0) {
      setBindLocationType('pathParams');
      setBindFieldName(params[0]);
      setCustomBindPointer(`/pathParams/${params[0]}`);
    } else if ((targetCase?.requestTemplate?.method || 'GET').toUpperCase() === 'GET') {
      setBindLocationType('queryParams');
      setBindFieldName('id');
      setCustomBindPointer('/queryParams/id');
    } else {
      setBindLocationType('body');
      setBindFieldName('userId');
      setCustomBindPointer('/body/userId');
    }
  };

  const openChainModal = () => {
    if (suiteCases.length < 2) {
      showToast('Cần ít nhất 2 Test Case trong Suite để nối chuỗi (Chain)', 'error');
      return;
    }
    const srcId = suiteCases[0].id;
    const tgtId = suiteCases[1].id;
    setChainSourceId(srcId);
    setChainTargetId(tgtId);
    setChainVarName('createdId');
    setChainSourceType('BODY');
    setChainJsonPath('$.id');
    setChainHeaderName('X-Session-Token');
    syncTargetBindDefaults(tgtId);
    setIsChainModalOpen(true);
  };

  const computedBindPointer = useMemo(() => {
    if (bindLocationType === 'custom') return customBindPointer.trim();
    const field = bindFieldName.trim().replace(/^\/+/, '');
    if (!field) return `/${bindLocationType}/id`;
    return `/${bindLocationType}/${field}`;
  }, [bindLocationType, bindFieldName, customBindPointer]);

  const targetCaseForChain = useMemo(
    () => suiteCases.find((tc) => tc.id === chainTargetId) || null,
    [suiteCases, chainTargetId]
  );
  const targetDetectedPathParams = useMemo(
    () => extractPathParamNames(targetCaseForChain?.requestTemplate?.path || ''),
    [targetCaseForChain]
  );

  const handleConfigureChain = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedSuite || !chainSourceId || !chainTargetId) return;
    if (chainSourceId === chainTargetId) {
      showToast('Bước nguồn (Step 1) và Bước đích (Step 2) phải khác nhau', 'error');
      return;
    }
    const varName = chainVarName.trim();
    const pointer = computedBindPointer;
    if (!varName || !pointer.startsWith('/')) {
      showToast('Vui lòng nhập tên biến và vị trí gắn hợp lệ (bắt đầu bằng /)', 'error');
      return;
    }

    const srcIndex = suiteCases.findIndex((tc) => tc.id === chainSourceId);
    const firstOrderIndex = srcIndex >= 0 ? srcIndex + 1 : 1;

    setChaining(true);
    try {
      await explorerApi.configureChain({
        suiteId: selectedSuite.id,
        firstOrderIndex,
        steps: [
          {
            testCaseId: chainSourceId,
            extractions: [
              chainSourceType === 'BODY'
                ? { variableName: varName, source: 'BODY', jsonPath: chainJsonPath.trim() }
                : { variableName: varName, source: 'HEADER', headerName: chainHeaderName.trim() },
            ],
            bindings: {},
          },
          {
            testCaseId: chainTargetId,
            extractions: [],
            bindings: { [pointer]: varName },
          },
        ],
      });
      showToast(`Đã nối chuỗi biến {{${varName}}} thành công!`, 'success');
      setIsChainModalOpen(false);
      setHighlightedVar(varName);
      setShowChainFlow(true);
      await loadSuiteCases(selectedSuite.id);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to configure test case chain', 'error');
    } finally {
      setChaining(false);
    }
  };

  const isCaseHighlighted = (tcId: string): boolean => {
    if (!highlightedVar) return false;
    const ex = chainAnalysis.extractionsByCaseId[tcId] || [];
    const cons = chainAnalysis.consumptionsByCaseId[tcId] || [];
    return ex.some((e) => e.variableName === highlightedVar) || cons.some((c) => c.variableName === highlightedVar);
  };

  if (loading) return <LoadingSpinner message="Đang tải danh sách bộ kiểm thử..." />;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '20px' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px' }}>
        <div>
          <h1 style={{ fontSize: '24px', fontWeight: 700 }}>Bộ kiểm thử (Test Suites) & Nối chuỗi API</h1>
          <p style={{ color: 'var(--text-muted)', fontSize: '14px', marginTop: '4px' }}>
            Tổ chức kịch bản kiểm thử, tạo/thêm nhiều Test Case trực tiếp và theo dõi luồng truyền biến giữa các API.
          </p>
        </div>

        <button
          onClick={openCreateSuite}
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
          <span>Tạo Suite mới</span>
        </button>
      </div>

      {suites.length === 0 ? (
        <EmptyState
          icon={FolderKanban}
          title="Chưa có bộ kiểm thử (Test Suite) nào"
          description="Tạo một Test Suite để gom các Test Case theo kịch bản và chạy kiểm thử trên môi trường đích."
          actionText="+ Tạo Suite mới"
          onAction={openCreateSuite}
        />
      ) : (
        <div className="split-layout">
          {/* Suite List Sidebar */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
            {suites.length > 3 && (
              <div style={{ position: 'relative' }}>
                <Search size={15} color="var(--text-dim)" style={{ position: 'absolute', left: '11px', top: '10px' }} />
                <input
                  type="text"
                  placeholder="Tìm kiếm Test Suite..."
                  value={suiteSearch}
                  onChange={(e) => setSuiteSearch(e.target.value)}
                  style={{ paddingLeft: '34px', fontSize: '13px' }}
                />
              </div>
            )}

            {filteredSuites.map((suite) => {
              const isSelected = selectedSuite?.id === suite.id;
              return (
                <div
                  key={suite.id}
                  onClick={() => setSelectedSuite(suite)}
                  style={{
                    backgroundColor: isSelected ? 'var(--bg-card-hover)' : 'var(--bg-card)',
                    border: `1px solid ${isSelected ? 'var(--primary)' : 'var(--border-color)'}`,
                    borderRadius: 'var(--radius-lg)',
                    padding: '15px',
                    cursor: 'pointer',
                    display: 'flex',
                    flexDirection: 'column',
                    gap: '10px',
                    boxShadow: isSelected ? '0 0 0 1px rgba(59,130,246,0.35)' : 'none',
                  }}
                >
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '8px' }}>
                    <span style={{ fontWeight: 600, fontSize: '15px' }}>{suite.name}</span>
                    <Badge variant="info">{suite.testCaseCount} cases</Badge>
                  </div>
                  {suite.description && (
                    <p style={{ fontSize: '12px', color: 'var(--text-muted)' }}>{suite.description}</p>
                  )}

                  <div
                    style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', paddingTop: '8px', borderTop: '1px solid var(--border-subtle)' }}
                    onClick={(e) => e.stopPropagation()}
                  >
                    <button
                      onClick={() => setRunModalSuiteId(suite.id)}
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        gap: '5px',
                        padding: '5px 10px',
                        backgroundColor: 'var(--success-bg)',
                        color: '#34d399',
                        borderRadius: '6px',
                        fontSize: '12px',
                        fontWeight: 600,
                      }}
                    >
                      <PlayCircle size={14} /> Chạy
                    </button>

                    <div style={{ display: 'flex', gap: '6px' }}>
                      <button
                        onClick={() => openEditSuite(suite)}
                        title="Sửa Suite"
                        style={{ padding: '5px', backgroundColor: 'rgba(255,255,255,0.05)', color: 'var(--text-muted)', borderRadius: '6px' }}
                      >
                        <Edit3 size={14} />
                      </button>
                      <button
                        onClick={() => handleDeleteSuite(suite)}
                        title="Xóa Suite"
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

          {/* Right Panel: Chain Pipeline + Suite Test Cases */}
          <div style={{ display: 'flex', flexDirection: 'column', gap: '16px', minWidth: 0 }}>
            {/* Visual API Chaining Flow Banner (auto-shown when chain exists!) */}
            {!casesLoading && chainAnalysis.hasChain && (
              <div
                style={{
                  backgroundColor: 'var(--bg-card)',
                  border: '1px solid rgba(99, 102, 241, 0.45)',
                  borderRadius: 'var(--radius-lg)',
                  padding: '16px 18px',
                  display: 'flex',
                  flexDirection: 'column',
                  gap: '14px',
                }}
              >
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '10px' }}>
                  <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                    <GitBranch size={17} color="#a5b4fc" />
                    <span style={{ fontWeight: 700, fontSize: '14px', color: '#e0e7ff' }}>
                      Sơ đồ truyền biến API Chaining
                    </span>
                    <span style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                      (Bấm vào tên biến để làm nổi bật các bước kết nối)
                    </span>
                  </div>

                  <div style={{ display: 'flex', alignItems: 'center', gap: '6px', flexWrap: 'wrap' }}>
                    {chainAnalysis.chainVariables.map((v) => {
                      const active = highlightedVar === v;
                      return (
                        <button
                          key={v}
                          type="button"
                          onClick={() => setHighlightedVar(active ? null : v)}
                          className={active ? 'chain-pill-active' : ''}
                          style={{
                            padding: '4px 10px',
                            borderRadius: '999px',
                            fontSize: '12px',
                            fontWeight: 600,
                            fontFamily: 'monospace',
                            backgroundColor: active ? '#6366f1' : 'rgba(99, 102, 241, 0.18)',
                            color: active ? '#fff' : '#c7d2fe',
                            border: `1px solid ${active ? '#818cf8' : 'rgba(99, 102, 241, 0.4)'}`,
                          }}
                        >
                          {`{{${v}}}`}
                        </button>
                      );
                    })}
                    <button
                      type="button"
                      onClick={() => setShowChainFlow(!showChainFlow)}
                      style={{
                        padding: '4px 10px',
                        borderRadius: '6px',
                        fontSize: '11px',
                        backgroundColor: 'rgba(255,255,255,0.06)',
                        color: 'var(--text-muted)',
                      }}
                    >
                      {showChainFlow ? 'Ẩn sơ đồ' : 'Hiện sơ đồ'}
                    </button>
                  </div>
                </div>

                {showChainFlow && (() => {
                  const chainedNodes = suiteCases
                    .map((tc, idx) => ({
                      tc,
                      stepNum: idx + 1,
                      ex: chainAnalysis.extractionsByCaseId[tc.id] || [],
                      cons: (chainAnalysis.consumptionsByCaseId[tc.id] || []).filter(
                        (c) => c.producerStepIndex !== null
                      ),
                    }))
                    .filter(({ ex, cons }) => ex.length > 0 || cons.length > 0);

                  return (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                      <div style={{ fontSize: '12px', color: 'var(--text-dim)' }}>
                        Chỉ hiển thị <strong style={{ color: '#c7d2fe' }}>{chainedNodes.length}</strong> bước có tham gia nối chuỗi (trong tổng số {suiteCases.length} bước của suite):
                      </div>
                      <div
                        style={{
                          display: 'flex',
                          alignItems: 'center',
                          gap: '4px',
                          overflowX: 'auto',
                          padding: '6px 2px 10px',
                        }}
                      >
                        {chainedNodes.map(({ tc, stepNum, ex, cons }, nodeIdx) => {
                          const highlighted = isCaseHighlighted(tc.id);
                          const nextNode = chainedNodes[nodeIdx + 1];
                          const carriedVars = nextNode ? nextNode.cons : [];

                          return (
                            <React.Fragment key={tc.id}>
                              <div
                                className="chain-node"
                                onClick={() => setViewingCase(tc)}
                                title="Bấm để xem chi tiết bước này"
                                style={{
                                  minWidth: '195px',
                                  maxWidth: '230px',
                                  flexShrink: 0,
                                  padding: '10px 12px',
                                  borderRadius: '10px',
                                  cursor: 'pointer',
                                  backgroundColor: highlighted
                                    ? 'rgba(99, 102, 241, 0.22)'
                                    : 'rgba(17, 28, 51, 0.9)',
                                  border: `1.5px solid ${
                                    highlighted
                                      ? '#818cf8'
                                      : ex.length > 0
                                        ? 'rgba(16, 185, 129, 0.55)'
                                        : 'rgba(6, 182, 212, 0.55)'
                                  }`,
                                  boxShadow: highlighted ? '0 0 14px rgba(99, 102, 241, 0.35)' : 'none',
                                  display: 'flex',
                                  flexDirection: 'column',
                                  gap: '6px',
                                }}
                              >
                                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '6px' }}>
                                  <span style={{ fontSize: '11px', fontWeight: 700, color: 'var(--text-dim)' }}>
                                    STEP #{stepNum}
                                  </span>
                                  <Badge method={tc.requestTemplate?.method || 'GET'}>
                                    {tc.requestTemplate?.method || 'GET'}
                                  </Badge>
                                </div>
                                <code
                                  style={{
                                    fontSize: '11px',
                                    color: 'var(--text-main)',
                                    whiteSpace: 'nowrap',
                                    overflow: 'hidden',
                                    textOverflow: 'ellipsis',
                                  }}
                                >
                                  {tc.requestTemplate?.path || '/'}
                                </code>

                                {/* IN / OUT badges on node */}
                                <div style={{ display: 'flex', flexWrap: 'wrap', gap: '4px', marginTop: '2px' }}>
                                  {ex.map((e, i) => (
                                    <span
                                      key={`out-${i}`}
                                      onClick={(ev) => {
                                        ev.stopPropagation();
                                        setHighlightedVar(highlightedVar === e.variableName ? null : e.variableName);
                                      }}
                                      style={{
                                        fontSize: '10px',
                                        fontWeight: 700,
                                        padding: '2px 6px',
                                        borderRadius: '4px',
                                        backgroundColor: 'rgba(16, 185, 129, 0.2)',
                                        color: '#34d399',
                                        fontFamily: 'monospace',
                                      }}
                                    >
                                      OUT: {`{{${e.variableName}}}`}
                                    </span>
                                  ))}
                                  {cons.map((c, i) => (
                                    <span
                                      key={`in-${i}`}
                                      onClick={(ev) => {
                                        ev.stopPropagation();
                                        setHighlightedVar(highlightedVar === c.variableName ? null : c.variableName);
                                      }}
                                      style={{
                                        fontSize: '10px',
                                        fontWeight: 700,
                                        padding: '2px 6px',
                                        borderRadius: '4px',
                                        backgroundColor: 'rgba(6, 182, 212, 0.2)',
                                        color: '#22d3ee',
                                        fontFamily: 'monospace',
                                      }}
                                    >
                                      IN: {`{{${c.variableName}}}`} ← #{c.producerStepIndex}
                                    </span>
                                  ))}
                                </div>
                              </div>

                              {nodeIdx < chainedNodes.length - 1 && (
                                <div style={{ display: 'flex', flexDirection: 'column', alignItems: 'center', flexShrink: 0, minWidth: '88px', padding: '0 4px' }}>
                                  {carriedVars.length > 0 && (
                                    <span
                                      title={`{{${carriedVars[0].variableName}}}`}
                                      style={{
                                        fontSize: '10px',
                                        color: '#c7d2fe',
                                        backgroundColor: 'rgba(99, 102, 241, 0.2)',
                                        padding: '1px 6px',
                                        borderRadius: '4px',
                                        fontFamily: 'monospace',
                                        marginBottom: '3px',
                                        whiteSpace: 'nowrap',
                                      }}
                                    >
                                      {carriedVars[0].variableName}
                                    </span>
                                  )}
                                  <svg width="72" height="16" viewBox="0 0 72 16" fill="none">
                                    <line
                                      x1="2"
                                      y1="8"
                                      x2="62"
                                      y2="8"
                                      stroke={carriedVars.length > 0 ? '#818cf8' : '#475569'}
                                      strokeWidth={carriedVars.length > 0 ? '2.2' : '1.5'}
                                      className={carriedVars.length > 0 ? 'chain-arrow-line' : ''}
                                    />
                                    <polygon
                                      points="62,3 70,8 62,13"
                                      fill={carriedVars.length > 0 ? '#818cf8' : '#475569'}
                                    />
                                  </svg>
                                </div>
                              )}
                            </React.Fragment>
                          );
                        })}
                      </div>
                    </div>
                  );
                })()}
              </div>
            )}

            {/* Selected Suite Test Cases Card */}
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
                <div>
                  <h3 style={{ fontSize: '16px', fontWeight: 600 }}>
                    {selectedSuite?.name} — Test Cases ({suiteCases.length})
                  </h3>
                  <span style={{ fontSize: '12px', color: 'var(--text-dim)' }}>
                    Chạy tuần tự từ #1 → #{suiteCases.length}. Bấm Xem / Sửa trực tiếp trên từng bước.
                  </span>
                </div>

                <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
                  {suiteCases.length >= 2 && (
                    <button
                      onClick={openChainModal}
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        gap: '6px',
                        padding: '7px 13px',
                        backgroundColor: 'rgba(99, 102, 241, 0.2)',
                        color: '#a5b4fc',
                        borderRadius: 'var(--radius)',
                        fontSize: '13px',
                        fontWeight: 600,
                      }}
                    >
                      <GitBranch size={15} /> Nối chuỗi (Chain)
                    </button>
                  )}
                  <button
                    onClick={() => setIsCreateInlineOpen(true)}
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      gap: '6px',
                      padding: '7px 13px',
                      backgroundColor: 'rgba(6, 182, 212, 0.18)',
                      color: '#22d3ee',
                      borderRadius: 'var(--radius)',
                      fontSize: '13px',
                      fontWeight: 600,
                    }}
                  >
                    <Plus size={15} /> Tạo Case mới
                  </button>
                  <button
                    onClick={openAddCaseModal}
                    style={{
                      display: 'flex',
                      alignItems: 'center',
                      gap: '6px',
                      padding: '7px 13px',
                      backgroundColor: 'var(--primary)',
                      color: '#fff',
                      borderRadius: 'var(--radius)',
                      fontSize: '13px',
                      fontWeight: 600,
                    }}
                  >
                    <Link2 size={15} /> Chọn từ kho
                  </button>
                  {selectedSuite && (
                    <button
                      onClick={() => setRunModalSuiteId(selectedSuite.id)}
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        gap: '6px',
                        padding: '7px 14px',
                        backgroundColor: 'var(--success)',
                        color: '#fff',
                        borderRadius: 'var(--radius)',
                        fontSize: '13px',
                        fontWeight: 600,
                      }}
                    >
                      <PlayCircle size={15} /> CHẠY TEST
                    </button>
                  )}
                </div>
              </div>

              {/* Filter Bar inside Suite */}
              {suiteCases.length > 0 && (
                <div style={{ padding: '12px 20px', borderBottom: '1px solid var(--border-subtle)', display: 'flex', gap: '10px', flexWrap: 'wrap', alignItems: 'center' }}>
                  <div style={{ position: 'relative', flex: '1 1 220px', maxWidth: '340px' }}>
                    <Search size={14} color="var(--text-dim)" style={{ position: 'absolute', left: '11px', top: '10px' }} />
                    <input
                      type="text"
                      placeholder="Tìm test case hoặc endpoint trong suite..."
                      value={caseSearch}
                      onChange={(e) => setCaseSearch(e.target.value)}
                      style={{ paddingLeft: '32px', fontSize: '13px', paddingTop: '6px', paddingBottom: '6px' }}
                    />
                  </div>
                  <select
                    value={caseTypeFilter}
                    onChange={(e) => setCaseTypeFilter(e.target.value)}
                    style={{ width: '175px', fontSize: '13px', paddingTop: '6px', paddingBottom: '6px' }}
                  >
                    <option value="ALL">Tất cả loại ({suiteCases.length})</option>
                    <option value="VALID">VALID</option>
                    <option value="BOUNDARY">BOUNDARY</option>
                    <option value="NEGATIVE">NEGATIVE</option>
                    <option value="MISSING_REQUIRED">MISSING_REQUIRED</option>
                    <option value="TYPE_ERROR">TYPE_ERROR</option>
                    <option value="AUTH">AUTH</option>
                  </select>
                </div>
              )}

              {casesLoading ? (
                <LoadingSpinner message="Đang tải các Test Case trong Suite..." />
              ) : suiteCases.length === 0 ? (
                <div style={{ padding: '24px' }}>
                  <EmptyState
                    icon={Link2}
                    title="Suite đang trống"
                    description="Bạn có thể tạo mới Test Case trực tiếp vào Suite hoặc chọn hàng loạt từ danh sách Test Case của dự án."
                    actionText="+ Tạo Case mới"
                    onAction={() => setIsCreateInlineOpen(true)}
                  />
                </div>
              ) : filteredSuiteCases.length === 0 ? (
                <div style={{ padding: '28px', textAlign: 'center', color: 'var(--text-muted)', fontSize: '14px' }}>
                  Không có Test Case nào khớp bộ lọc tìm kiếm.
                </div>
              ) : (
                <>
                  <div className="table-scroll">
                    <table>
                      <thead>
                        <tr>
                          <th style={{ width: '48px' }}>#</th>
                          <th>Tên Test Case & Luồng biến</th>
                          <th>Loại</th>
                          <th>Request</th>
                          <th style={{ textAlign: 'right' }}>Thao tác</th>
                        </tr>
                      </thead>
                      <tbody>
                        {paginatedSuiteCases.map(({ tc, stepNum }) => {
                          const ex = chainAnalysis.extractionsByCaseId[tc.id] || [];
                          const cons = chainAnalysis.consumptionsByCaseId[tc.id] || [];
                          const highlighted = isCaseHighlighted(tc.id);
                          return (
                            <tr key={tc.id} className={highlighted ? 'chain-highlight-row' : ''}>
                              <td style={{ color: 'var(--text-dim)', fontWeight: 600 }}>{stepNum}</td>
                              <td style={{ fontWeight: 500 }}>
                                <div style={{ display: 'flex', alignItems: 'center', gap: '6px', flexWrap: 'wrap' }}>
                                  <span>{tc.name}</span>
                                </div>
                                {(ex.length > 0 || cons.length > 0) && (
                                  <div style={{ display: 'flex', flexWrap: 'wrap', gap: '5px', marginTop: '5px' }}>
                                    {ex.map((e, i) => (
                                      <span
                                        key={`ex-${i}`}
                                        onClick={() => setHighlightedVar(highlightedVar === e.variableName ? null : e.variableName)}
                                        title={`Trích xuất từ ${e.source}: ${e.selector}`}
                                        style={{
                                          cursor: 'pointer',
                                          fontSize: '11px',
                                          fontWeight: 600,
                                          padding: '2px 7px',
                                          borderRadius: '999px',
                                          backgroundColor: 'rgba(16, 185, 129, 0.16)',
                                          color: '#34d399',
                                          border: '1px solid rgba(16, 185, 129, 0.35)',
                                          fontFamily: 'monospace',
                                        }}
                                      >
                                        OUT {`{{${e.variableName}}}`} ({e.selector})
                                      </span>
                                    ))}
                                    {cons.map((c, i) => (
                                      <span
                                        key={`in-${i}`}
                                        onClick={() => c.producerStepIndex && setHighlightedVar(highlightedVar === c.variableName ? null : c.variableName)}
                                        title={`Dùng tại: ${c.locations.join(', ')}`}
                                        style={{
                                          cursor: c.producerStepIndex ? 'pointer' : 'default',
                                          fontSize: '11px',
                                          fontWeight: 600,
                                          padding: '2px 7px',
                                          borderRadius: '999px',
                                          backgroundColor: c.producerStepIndex
                                            ? 'rgba(6, 182, 212, 0.16)'
                                            : 'rgba(245, 158, 11, 0.14)',
                                          color: c.producerStepIndex ? '#22d3ee' : '#fbbf24',
                                          border: `1px solid ${
                                            c.producerStepIndex
                                              ? 'rgba(6, 182, 212, 0.35)'
                                              : 'rgba(245, 158, 11, 0.3)'
                                          }`,
                                          fontFamily: 'monospace',
                                        }}
                                      >
                                        {c.producerStepIndex
                                          ? `IN {{${c.variableName}}} ← Step #${c.producerStepIndex}`
                                          : `ENV {{${c.variableName}}}`}
                                      </span>
                                    ))}
                                  </div>
                                )}
                              </td>
                              <td>{renderTestTypeBadge(tc.testType)}</td>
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
                              <td style={{ textAlign: 'right' }}>
                                <div style={{ display: 'inline-flex', gap: '6px' }}>
                                  <button
                                    onClick={() => setViewingCase(tc)}
                                    title="Xem chi tiết Request & Assertions"
                                    style={{ padding: '5px 8px', backgroundColor: 'rgba(255,255,255,0.06)', color: 'var(--text-muted)', borderRadius: '6px', fontSize: '12px', display: 'inline-flex', alignItems: 'center', gap: '4px' }}
                                  >
                                    <Eye size={13} /> Xem
                                  </button>
                                  <button
                                    onClick={() => setEditingCase(tc)}
                                    title="Sửa trực tiếp Test Case"
                                    style={{ padding: '5px 8px', backgroundColor: 'rgba(59,130,246,0.14)', color: '#93c5fd', borderRadius: '6px', fontSize: '12px', display: 'inline-flex', alignItems: 'center', gap: '4px' }}
                                  >
                                    <Edit3 size={13} /> Sửa
                                  </button>
                                  <button
                                    onClick={() => handleRemoveCase(tc.id)}
                                    title="Gỡ khỏi suite"
                                    style={{
                                      display: 'inline-flex',
                                      alignItems: 'center',
                                      gap: '4px',
                                      padding: '5px 8px',
                                      backgroundColor: 'rgba(239,68,68,0.1)',
                                      color: '#f87171',
                                      borderRadius: '6px',
                                      fontSize: '12px',
                                    }}
                                  >
                                    <Unlink size={13} />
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
                    currentPage={casePage}
                    totalItems={filteredSuiteCases.length}
                    pageSize={casePageSize}
                    onPageChange={setCasePage}
                    onPageSizeChange={setCasePageSize}
                  />
                </>
              )}
            </div>
          </div>
        </div>
      )}

      {/* Suite Create/Edit Modal */}
      <Modal
        isOpen={isSuiteModalOpen}
        onClose={() => setIsSuiteModalOpen(false)}
        title={editingSuite ? 'Chỉnh sửa Test Suite' : 'Tạo Test Suite mới'}
      >
        <form onSubmit={handleSaveSuite} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <div>
            <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
              Tên Test Suite *
            </label>
            <input
              type="text"
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="vd: Kiểm thử luồng đăng ký & đặt hàng"
              required
            />
          </div>
          <div>
            <label style={{ display: 'block', fontSize: '13px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
              Mô tả
            </label>
            <textarea
              rows={3}
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Mục đích của bộ kiểm thử..."
            />
          </div>
          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '8px' }}>
            <button
              type="button"
              onClick={() => setIsSuiteModalOpen(false)}
              style={{ padding: '8px 16px', backgroundColor: 'transparent', color: 'var(--text-muted)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius)' }}
            >
              Hủy
            </button>
            <button
              type="submit"
              disabled={saving}
              style={{ padding: '8px 18px', backgroundColor: 'var(--primary)', color: '#fff', borderRadius: 'var(--radius)', fontWeight: 600 }}
            >
              {saving ? 'Đang lưu...' : 'Lưu Suite'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Upgraded Multi-Select Searchable Add Test Cases Modal */}
      <Modal
        isOpen={isAddCaseModalOpen}
        onClose={() => setIsAddCaseModalOpen(false)}
        title={`Thêm Test Case vào "${selectedSuite?.name || ''}"`}
        maxWidth="820px"
      >
        <div style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '10px' }}>
            <span style={{ fontSize: '13px', color: 'var(--text-muted)' }}>
              Tìm kiếm &amp; tick chọn nhiều Test Case cùng lúc (hỗ trợ danh sách lớn), hoặc tạo mới trực tiếp.
            </span>
            <button
              type="button"
              onClick={() => {
                setIsAddCaseModalOpen(false);
                setIsCreateInlineOpen(true);
              }}
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: '6px',
                padding: '6px 12px',
                backgroundColor: 'rgba(6, 182, 212, 0.18)',
                color: '#22d3ee',
                borderRadius: 'var(--radius)',
                fontSize: '12px',
                fontWeight: 600,
              }}
            >
              <Plus size={14} /> Tạo Test Case mới vào Suite
            </button>
          </div>

          {/* Search & Filters */}
          <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap' }}>
            <div style={{ position: 'relative', flex: '1 1 240px' }}>
              <Search size={15} color="var(--text-dim)" style={{ position: 'absolute', left: '11px', top: '10px' }} />
              <input
                type="text"
                placeholder="Tìm theo tên hoặc đường dẫn (/api/v1/...)..."
                value={pickerSearch}
                onChange={(e) => setPickerSearch(e.target.value)}
                style={{ paddingLeft: '34px' }}
              />
            </div>
            <select value={pickerType} onChange={(e) => setPickerType(e.target.value)} style={{ width: '165px' }}>
              <option value="ALL">Tất cả loại</option>
              <option value="VALID">VALID</option>
              <option value="BOUNDARY">BOUNDARY</option>
              <option value="NEGATIVE">NEGATIVE</option>
              <option value="MISSING_REQUIRED">MISSING_REQUIRED</option>
              <option value="TYPE_ERROR">TYPE_ERROR</option>
              <option value="AUTH">AUTH</option>
            </select>
            <select value={pickerMethod} onChange={(e) => setPickerMethod(e.target.value)} style={{ width: '125px' }}>
              <option value="ALL">Tất cả Method</option>
              <option value="GET">GET</option>
              <option value="POST">POST</option>
              <option value="PUT">PUT</option>
              <option value="DELETE">DELETE</option>
              <option value="PATCH">PATCH</option>
            </select>
          </div>

          {availableCasesToAdd.length === 0 ? (
            <div style={{ padding: '24px', textAlign: 'center', color: 'var(--text-muted)', border: '1px dashed var(--border-color)', borderRadius: 'var(--radius)' }}>
              Tất cả Test Case của dự án đã nằm trong Suite này. Bấm <strong>"Tạo Test Case mới vào Suite"</strong> ở góc trên để thêm ca mới!
            </div>
          ) : filteredPickerCases.length === 0 ? (
            <div style={{ padding: '24px', textAlign: 'center', color: 'var(--text-muted)', border: '1px dashed var(--border-color)', borderRadius: 'var(--radius)' }}>
              Không tìm thấy Test Case phù hợp từ khóa "{pickerSearch}".
            </div>
          ) : (
            <div style={{ border: '1px solid var(--border-color)', borderRadius: 'var(--radius)', overflow: 'hidden' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '8px 14px', backgroundColor: 'rgba(17,28,51,0.65)', borderBottom: '1px solid var(--border-color)', fontSize: '12px' }}>
                <button
                  type="button"
                  onClick={toggleSelectAllOnPage}
                  style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', backgroundColor: 'transparent', color: 'var(--text-main)', fontSize: '12px', fontWeight: 600 }}
                >
                  {paginatedPickerCases.length > 0 && paginatedPickerCases.every((c) => selectedIdsToAdd.includes(c.id)) ? (
                    <CheckSquare size={15} color="var(--primary)" />
                  ) : (
                    <Square size={15} color="var(--text-dim)" />
                  )}
                  Chọn tất cả trang này ({paginatedPickerCases.length})
                </button>
                <div style={{ display: 'flex', alignItems: 'center', gap: '10px' }}>
                  <span style={{ color: 'var(--text-muted)' }}>
                    Đã chọn: <strong style={{ color: '#60a5fa' }}>{selectedIdsToAdd.length}</strong> / {filteredPickerCases.length} khớp lọc
                  </span>
                  {selectedIdsToAdd.length > 0 && (
                    <button
                      type="button"
                      onClick={() => setSelectedIdsToAdd([])}
                      style={{ backgroundColor: 'transparent', color: '#f87171', fontSize: '12px' }}
                    >
                      Bỏ chọn
                    </button>
                  )}
                </div>
              </div>

              <div style={{ maxHeight: '320px', overflowY: 'auto' }}>
                <table>
                  <tbody>
                    {paginatedPickerCases.map((tc) => {
                      const checked = selectedIdsToAdd.includes(tc.id);
                      return (
                        <tr
                          key={tc.id}
                          onClick={() => toggleSelectCase(tc.id)}
                          style={{
                            cursor: 'pointer',
                            backgroundColor: checked ? 'rgba(59, 130, 246, 0.12)' : 'transparent',
                          }}
                        >
                          <td style={{ width: '38px', paddingRight: '4px' }}>
                            {checked ? (
                              <CheckSquare size={16} color="var(--primary)" />
                            ) : (
                              <Square size={16} color="var(--text-dim)" />
                            )}
                          </td>
                          <td style={{ fontWeight: 500, fontSize: '13px' }}>{tc.name}</td>
                          <td style={{ width: '120px' }}>{renderTestTypeBadge(tc.testType)}</td>
                          <td>
                            <div style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
                              <Badge method={tc.requestTemplate?.method || 'GET'}>
                                {tc.requestTemplate?.method || 'GET'}
                              </Badge>
                              <code style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                                {tc.requestTemplate?.path || '/'}
                              </code>
                            </div>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>

              <Pagination
                currentPage={pickerPage}
                totalItems={filteredPickerCases.length}
                pageSize={pickerPageSize}
                onPageChange={setPickerPage}
                compact
              />
            </div>
          )}

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
            <button
              type="button"
              onClick={() => setIsAddCaseModalOpen(false)}
              style={{ padding: '8px 16px', backgroundColor: 'transparent', color: 'var(--text-muted)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius)' }}
            >
              Hủy
            </button>
            <button
              type="button"
              onClick={handleBulkAddCases}
              disabled={selectedIdsToAdd.length === 0 || addingCases}
              style={{
                padding: '8px 18px',
                backgroundColor: 'var(--primary)',
                color: '#fff',
                borderRadius: 'var(--radius)',
                fontWeight: 600,
                opacity: selectedIdsToAdd.length === 0 || addingCases ? 0.5 : 1,
              }}
            >
              {addingCases ? 'Đang thêm...' : `Thêm ${selectedIdsToAdd.length || ''} mục đã chọn vào Suite`}
            </button>
          </div>
        </div>
      </Modal>

      {/* Friendly Visual Chain Steps Modal */}
      <Modal
        isOpen={isChainModalOpen}
        onClose={() => setIsChainModalOpen(false)}
        title="Cấu hình nối chuỗi API (Trích biến & Truyền sang bước sau)"
        maxWidth="680px"
      >
        <form onSubmit={handleConfigureChain} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <div style={{ padding: '10px 14px', borderRadius: 'var(--radius)', backgroundColor: 'rgba(99,102,241,0.1)', border: '1px solid rgba(99,102,241,0.3)', fontSize: '13px', color: '#c7d2fe', display: 'flex', alignItems: 'center', gap: '8px' }}>
            <Sparkles size={16} style={{ flexShrink: 0 }} />
            <span>
              Chọn bước nguồn để rút giá trị từ phản hồi (ví dụ <code>$.id</code>), sau đó chọn vị trí gắn trực quan ở bước đích mà không cần nhớ cú pháp JSON Pointer.
            </span>
          </div>

          {/* Step 1: Producer */}
          <div style={{ padding: '14px', borderRadius: 'var(--radius)', border: '1px solid rgba(16,185,129,0.35)', backgroundColor: 'rgba(16,185,129,0.05)', display: 'flex', flexDirection: 'column', gap: '10px' }}>
            <div style={{ fontSize: '12px', fontWeight: 700, color: '#34d399', textTransform: 'uppercase' }}>
              1. Bước nguồn — Trích xuất giá trị (Producer)
            </div>
            <select value={chainSourceId} onChange={(e) => setChainSourceId(e.target.value)} required>
              {suiteCases.map((tc, i) => (
                <option key={tc.id} value={tc.id}>
                  Step #{i + 1}: [{tc.testType}] {tc.name} ({tc.requestTemplate?.method} {tc.requestTemplate?.path})
                </option>
              ))}
            </select>

            <div style={{ display: 'grid', gridTemplateColumns: '1fr 120px 1fr', gap: '10px' }}>
              <div>
                <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
                  Tên biến lưu tạm *
                </label>
                <input
                  type="text"
                  value={chainVarName}
                  onChange={(e) => setChainVarName(e.target.value)}
                  placeholder="createdId"
                  required
                />
              </div>
              <div>
                <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
                  Lấy từ *
                </label>
                <select
                  value={chainSourceType}
                  onChange={(e) => setChainSourceType(e.target.value as 'BODY' | 'HEADER')}
                >
                  <option value="BODY">JSON Body</option>
                  <option value="HEADER">HTTP Header</option>
                </select>
              </div>
              <div>
                <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
                  {chainSourceType === 'BODY' ? 'JSONPath *' : 'Header Name *'}
                </label>
                {chainSourceType === 'BODY' ? (
                  <input
                    type="text"
                    value={chainJsonPath}
                    onChange={(e) => setChainJsonPath(e.target.value)}
                    placeholder="$.id"
                    required
                  />
                ) : (
                  <input
                    type="text"
                    value={chainHeaderName}
                    onChange={(e) => setChainHeaderName(e.target.value)}
                    placeholder="X-Session-Token"
                    required
                  />
                )}
              </div>
            </div>

            {chainSourceType === 'BODY' && (
              <div style={{ display: 'flex', alignItems: 'center', gap: '6px', flexWrap: 'wrap', fontSize: '11px' }}>
                <span style={{ color: 'var(--text-dim)' }}>Gợi ý nhanh:</span>
                {['$.id', '$.data.id', '$.token', '$.accessToken', '$.user.id'].map((preset) => (
                  <button
                    key={preset}
                    type="button"
                    onClick={() => setChainJsonPath(preset)}
                    style={{ padding: '2px 8px', borderRadius: '4px', backgroundColor: 'rgba(255,255,255,0.06)', color: 'var(--text-muted)', fontFamily: 'monospace', fontSize: '11px' }}
                  >
                    {preset}
                  </button>
                ))}
              </div>
            )}
          </div>

          <div style={{ display: 'flex', justifyContent: 'center', alignItems: 'center', gap: '8px', color: '#818cf8', fontSize: '12px', fontWeight: 600 }}>
            <ArrowRight size={16} /> Truyền giá trị qua biến <code>{`{{${chainVarName || 'var'}}}`}</code> <ArrowRight size={16} />
          </div>

          {/* Step 2: Consumer */}
          <div style={{ padding: '14px', borderRadius: 'var(--radius)', border: '1px solid rgba(6,182,212,0.35)', backgroundColor: 'rgba(6,182,212,0.05)', display: 'flex', flexDirection: 'column', gap: '10px' }}>
            <div style={{ fontSize: '12px', fontWeight: 700, color: '#22d3ee', textTransform: 'uppercase' }}>
              2. Bước đích — Nhận và gắn biến vào Request (Consumer)
            </div>
            <select
              value={chainTargetId}
              onChange={(e) => {
                setChainTargetId(e.target.value);
                syncTargetBindDefaults(e.target.value);
              }}
              required
            >
              {suiteCases.map((tc, i) => (
                <option key={tc.id} value={tc.id}>
                  Step #{i + 1}: [{tc.testType}] {tc.name} ({tc.requestTemplate?.method} {tc.requestTemplate?.path})
                </option>
              ))}
            </select>

            <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: '10px' }}>
              <div>
                <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
                  Vị trí gắn vào Request *
                </label>
                <select
                  value={bindLocationType}
                  onChange={(e) => setBindLocationType(e.target.value as BindLocationType)}
                >
                  <option value="pathParams">Path Param (thay {'{id}'} trên URL)</option>
                  <option value="queryParams">Query Param (?key=value)</option>
                  <option value="headers">HTTP Header (vd: Authorization)</option>
                  <option value="body">JSON Body Field (vd: userId)</option>
                  <option value="custom">Tự nhập JSON Pointer nâng cao</option>
                </select>
              </div>
              <div>
                <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
                  {bindLocationType === 'custom' ? 'JSON Pointer *' : 'Tên trường / tham số *'}
                </label>
                {bindLocationType === 'custom' ? (
                  <input
                    type="text"
                    value={customBindPointer}
                    onChange={(e) => setCustomBindPointer(e.target.value)}
                    placeholder="/pathParams/id"
                    required
                  />
                ) : (
                  <input
                    type="text"
                    value={bindFieldName}
                    onChange={(e) => setBindFieldName(e.target.value)}
                    placeholder={bindLocationType === 'headers' ? 'Authorization' : 'id'}
                    required
                  />
                )}
              </div>
            </div>

            {targetDetectedPathParams.length > 0 && bindLocationType === 'pathParams' && (
              <div style={{ display: 'flex', alignItems: 'center', gap: '6px', flexWrap: 'wrap', fontSize: '11px' }}>
                <span style={{ color: 'var(--text-dim)' }}>Path param phát hiện từ URL đích:</span>
                {targetDetectedPathParams.map((p) => (
                  <button
                    key={p}
                    type="button"
                    onClick={() => setBindFieldName(p)}
                    style={{ padding: '2px 8px', borderRadius: '4px', backgroundColor: 'rgba(6,182,212,0.2)', color: '#67e8f9', fontFamily: 'monospace', fontSize: '11px' }}
                  >
                    {p}
                  </button>
                ))}
              </div>
            )}

            <div style={{ fontSize: '12px', color: 'var(--text-muted)', padding: '8px 10px', borderRadius: '6px', backgroundColor: 'rgba(0,0,0,0.25)', display: 'flex', alignItems: 'center', gap: '8px' }}>
              <Layers size={14} color="#a5b4fc" />
              <span>
                JSON Pointer tự sinh: <code style={{ color: '#a5b4fc' }}>{computedBindPointer}</code> → nhận{' '}
                <code style={{ color: '#34d399' }}>{`{{${chainVarName || 'var'}}}`}</code>
              </span>
            </div>
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '4px' }}>
            <button
              type="button"
              onClick={() => setIsChainModalOpen(false)}
              style={{ padding: '8px 16px', backgroundColor: 'transparent', color: 'var(--text-muted)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius)' }}
            >
              Hủy
            </button>
            <button
              type="submit"
              disabled={chaining}
              style={{ padding: '8px 18px', backgroundColor: 'var(--primary)', color: '#fff', borderRadius: 'var(--radius)', fontWeight: 600 }}
            >
              {chaining ? 'Đang lưu nối chuỗi...' : 'Lưu nối chuỗi'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Quick View TestCase Modal right inside Suite */}
      <Modal
        isOpen={!!viewingCase}
        onClose={() => setViewingCase(null)}
        title={viewingCase?.name || 'Test Case Details'}
        maxWidth="740px"
      >
        {viewingCase && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '14px' }}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '10px' }}>
              <div style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
                {renderTestTypeBadge(viewingCase.testType)}
                <Badge method={viewingCase.requestTemplate?.method || 'GET'}>
                  {viewingCase.requestTemplate?.method || 'GET'}
                </Badge>
                <code>{viewingCase.requestTemplate?.path}</code>
              </div>
              <button
                onClick={() => {
                  const target = viewingCase;
                  setViewingCase(null);
                  setEditingCase(target);
                }}
                style={{ display: 'inline-flex', alignItems: 'center', gap: '5px', padding: '6px 12px', backgroundColor: 'var(--primary)', color: '#fff', borderRadius: '6px', fontSize: '12px', fontWeight: 600 }}
              >
                <Edit3 size={13} /> Sửa Test Case
              </button>
            </div>
            <div>
              <h4 style={{ fontSize: '12px', color: 'var(--text-muted)', marginBottom: '6px' }}>Request Template</h4>
              <pre>{JSON.stringify(viewingCase.requestTemplate, null, 2)}</pre>
            </div>
            <div>
              <h4 style={{ fontSize: '12px', color: 'var(--text-muted)', marginBottom: '6px' }}>Assertion Rules</h4>
              <pre>{JSON.stringify(viewingCase.assertionRules, null, 2)}</pre>
            </div>
            {viewingCase.extractionRules && viewingCase.extractionRules.length > 0 && (
              <div>
                <h4 style={{ fontSize: '12px', color: 'var(--text-muted)', marginBottom: '6px' }}>Extraction Rules (Chaining)</h4>
                <pre>{JSON.stringify(viewingCase.extractionRules, null, 2)}</pre>
              </div>
            )}
          </div>
        )}
      </Modal>

      {/* Create New Case Directly Into Suite */}
      <TestCaseEditorModal
        isOpen={isCreateInlineOpen}
        onClose={() => setIsCreateInlineOpen(false)}
        title={`Tạo Test Case mới → Thêm vào "${selectedSuite?.name || ''}"`}
        submitLabel="Tạo & Thêm vào Suite"
        onSubmit={handleCreateInlineCase}
      />

      {/* Edit Existing Case Directly Inside Suite */}
      <TestCaseEditorModal
        isOpen={!!editingCase}
        onClose={() => setEditingCase(null)}
        initialCase={editingCase}
        onSubmit={handleUpdateInlineCase}
      />

      {projectId && (
        <RunModal
          isOpen={!!runModalSuiteId}
          onClose={() => setRunModalSuiteId(null)}
          projectId={projectId}
          defaultSuiteId={runModalSuiteId || undefined}
        />
      )}
    </div>
  );
};
