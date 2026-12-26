import React, { useEffect, useState } from 'react';
import { useNavigate, useParams } from 'react-router-dom';
import {
  FileJson,
  Upload,
  Sparkles,
  Eye,
  CheckCircle2,
  FolderPlus,
  Layers,
  Globe,
  Trash2,
  Search,
  Bot,
} from 'lucide-react';
import { explorerApi } from '../api/explorerApi';
import { suiteApi } from '../api/suiteApi';
import { ApiOperation, ApiSpec, TestSuite } from '../types';
import { useToast } from '../context/ToastContext';
import { LoadingSpinner } from '../components/common/LoadingSpinner';
import { EmptyState } from '../components/common/EmptyState';
import { Modal } from '../components/common/Modal';
import { Badge } from '../components/common/Badge';
import { Pagination } from '../components/common/Pagination';
import { formatDateTime } from '../utils/formatters';

const SAMPLE_API_OPENAPI_YAML = `openapi: 3.0.3
info:
  title: Sample Target API (Users & Demo Store)
  version: 1.0.0
components:
  securitySchemes:
    bearerAuth:
      type: http
      scheme: bearer
paths:
  /api/v1/users:
    post:
      operationId: createUser
      summary: Create user (min age 18)
      requestBody:
        required: true
        content:
          application/json:
            schema:
              type: object
              required: [username, email, age]
              properties:
                username:
                  type: string
                  minLength: 3
                  maxLength: 50
                email:
                  type: string
                  format: email
                age:
                  type: integer
                  minimum: 18
                  maximum: 120
                role:
                  type: string
                  enum: [MEMBER, ADMIN]
      responses:
        '201':
          description: Created
          content:
            application/json:
              schema:
                type: object
                required: [id, username, email, age]
                properties:
                  id:
                    type: string
                    format: uuid
                  username:
                    type: string
                  email:
                    type: string
                  age:
                    type: integer
        '400':
          description: Validation error
    get:
      operationId: getAllUsers
      summary: List all users
      responses:
        '200':
          description: OK
          content:
            application/json:
              schema:
                type: array
                items:
                  type: object
  /api/v1/products:
    post:
      operationId: createProduct
      summary: Create product (Bug #1 - Missing validation)
      requestBody:
        required: true
        content:
          application/json:
            schema:
              type: object
              required: [name, price]
              properties:
                name:
                  type: string
                  minLength: 2
                price:
                  type: number
                  minimum: 1
                stock:
                  type: integer
                  minimum: 0
      responses:
        '201':
          description: Created
          content:
            application/json:
              schema:
                type: object
                required: [id, name, price]
                properties:
                  id:
                    type: string
                  name:
                    type: string
                  price:
                    type: number
        '400':
          description: Bad request
  /api/v1/products/{id}:
    get:
      operationId: getProductById
      summary: Get product by ID (Bug #3 - Schema mismatch)
      parameters:
        - name: id
          in: path
          required: true
          schema:
            type: string
            default: 11111111-1111-1111-1111-111111111111
      responses:
        '200':
          description: OK
          content:
            application/json:
              schema:
                type: object
                required: [id, name, price]
                properties:
                  id:
                    type: string
                  name:
                    type: string
                  price:
                    type: number
                  stock:
                    type: integer
  /api/v1/orders:
    post:
      operationId: createOrder
      summary: Create order (Bug #2 - HTTP 500 when required fields omitted)
      requestBody:
        required: true
        content:
          application/json:
            schema:
              type: object
              required: [productId, customerEmail, quantity]
              properties:
                productId:
                  type: string
                  format: uuid
                customerEmail:
                  type: string
                  format: email
                quantity:
                  type: integer
                  minimum: 1
      responses:
        '201':
          description: Order created
        '400':
          description: Invalid request
  /api/v1/orders/admin:
    get:
      operationId: getAdminOrders
      summary: List admin orders (Bug #5 - Missing auth check)
      security:
        - bearerAuth: []
      responses:
        '200':
          description: OK
        '401':
          description: Unauthorized
`;

const methodColor = (method: string): 'success' | 'info' | 'warning' | 'danger' | 'neutral' => {
  switch (method.toUpperCase()) {
    case 'GET':
      return 'info';
    case 'POST':
      return 'success';
    case 'PUT':
    case 'PATCH':
      return 'warning';
    case 'DELETE':
      return 'danger';
    default:
      return 'neutral';
  }
};

export const ApiSpecsPage: React.FC = () => {
  const { id: projectId } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const { showToast } = useToast();

  const [specs, setSpecs] = useState<ApiSpec[]>([]);
  const [selectedSpecId, setSelectedSpecId] = useState<string>('');
  const [operations, setOperations] = useState<ApiOperation[]>([]);
  const [suites, setSuites] = useState<TestSuite[]>([]);
  const [loading, setLoading] = useState(true);

  // Import modal state
  const [isImportOpen, setIsImportOpen] = useState(false);
  const [filename, setFilename] = useState('sample-api.yaml');
  const [rawContent, setRawContent] = useState('');
  const [specUrl, setSpecUrl] = useState('');
  const [importingUrl, setImportingUrl] = useState(false);
  const [importing, setImporting] = useState(false);

  // Generate modal state
  const [generateTarget, setGenerateTarget] = useState<{ type: 'spec' | 'operation'; id: string; label: string } | null>(null);
  const [suiteMode, setSuiteMode] = useState<'new' | 'existing' | 'none'>('new');
  const [selectedSuiteId, setSelectedSuiteId] = useState('');
  const [newSuiteName, setNewSuiteName] = useState('Auto-Generated OpenAPI Suite');
  const [generating, setGenerating] = useState(false);

  // Inspect operation modal
  const [inspectOp, setInspectOp] = useState<ApiOperation | null>(null);

  // Delete spec confirmation modal
  const [specToDelete, setSpecToDelete] = useState<ApiSpec | null>(null);
  const [deletingSpec, setDeletingSpec] = useState(false);

  // Endpoint filter & pagination
  const [opSearch, setOpSearch] = useState('');
  const [opMethodFilter, setOpMethodFilter] = useState('ALL');
  const [opPage, setOpPage] = useState(1);
  const [opPageSize, setOpPageSize] = useState(12);

  const loadSpecsAndSuites = async (selectId?: string) => {
    if (!projectId) return;
    setLoading(true);
    try {
      const [specsData, suitesData] = await Promise.all([
        explorerApi.getSpecsByProject(projectId),
        suiteApi.getSuites(projectId),
      ]);
      setSpecs(specsData);
      setSuites(suitesData);
      if (suitesData.length > 0 && !selectedSuiteId) {
        setSelectedSuiteId(suitesData[0].id);
      }
      const candidateId = selectId ?? selectedSpecId;
      const nextSpecId =
        candidateId && specsData.some((s) => s.id === candidateId)
          ? candidateId
          : specsData.length > 0
            ? specsData[0].id
            : '';
      setSelectedSpecId(nextSpecId);
      if (nextSpecId) {
        const ops = await explorerApi.getOperationsBySpec(nextSpecId);
        setOperations(ops);
      } else {
        setOperations([]);
      }
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to load API specs', 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    loadSpecsAndSuites();
  }, [projectId]);

  const handleSelectSpec = async (specId: string) => {
    setSelectedSpecId(specId);
    setOpPage(1);
    setOpSearch('');
    setOpMethodFilter('ALL');
    try {
      const ops = await explorerApi.getOperationsBySpec(specId);
      setOperations(ops);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to load operations', 'error');
    }
  };

  const handleFileSelected = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    setFilename(file.name);
    const text = await file.text();
    setRawContent(text);
  };

  const handleImportUrl = async () => {
    if (!projectId || !specUrl.trim()) {
      showToast('Enter an HTTP/HTTPS OpenAPI URL first', 'error');
      return;
    }
    setImportingUrl(true);
    try {
      const res = await explorerApi.importSpecFromUrl(projectId, specUrl.trim());
      showToast(`Imported "${res.spec.title}" from URL (${res.operations.length} operations)!`, 'success');
      setIsImportOpen(false);
      setSpecUrl('');
      await loadSpecsAndSuites(res.spec.id);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to fetch/parse OpenAPI from URL', 'error');
    } finally {
      setImportingUrl(false);
    }
  };

  const handleImport = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!projectId || !filename.trim() || !rawContent.trim()) return;
    setImporting(true);
    try {
      const res = await explorerApi.importSpec(projectId, filename.trim(), rawContent);
      showToast(`Imported "${res.spec.title}" with ${res.operations.length} operations!`, 'success');
      setIsImportOpen(false);
      setRawContent('');
      await loadSpecsAndSuites(res.spec.id);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to parse OpenAPI specification', 'error');
    } finally {
      setImporting(false);
    }
  };

  const openGenerateModal = (type: 'spec' | 'operation', id: string, label: string) => {
    setGenerateTarget({ type, id, label });
    setNewSuiteName(type === 'spec' ? `${label} - Auto Suite` : `${label} Suite`);
    setSuiteMode(suites.length > 0 ? 'existing' : 'new');
  };

  const handleGenerate = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!generateTarget) return;
    setGenerating(true);
    try {
      const payload =
        suiteMode === 'existing'
          ? { suiteId: selectedSuiteId || undefined }
          : suiteMode === 'new'
            ? { newSuiteName: newSuiteName.trim() || 'Auto-Generated Suite' }
            : {};

      const res =
        generateTarget.type === 'spec'
          ? await explorerApi.generateTestsForSpec(generateTarget.id, payload)
          : await explorerApi.generateTestsForOperation(generateTarget.id, payload);

      const skippedNote =
        res.skippedOperations.length > 0 ? ` (${res.skippedOperations.length} skipped)` : '';
      showToast(`Generated ${res.generatedCount} test cases${skippedNote}!`, 'success');
      setGenerateTarget(null);
      if (res.suiteId) {
        navigate(`/projects/${projectId}/suites`);
      } else {
        navigate(`/projects/${projectId}/test-cases`);
      }
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to generate test cases', 'error');
    } finally {
      setGenerating(false);
    }
  };

  const handleDeleteSpec = async () => {
    if (!specToDelete) return;
    setDeletingSpec(true);
    try {
      await explorerApi.deleteSpec(specToDelete.id);
      showToast(`Deleted "${specToDelete.title}" and its associated operations & test cases`, 'success');
      const deletedId = specToDelete.id;
      setSpecToDelete(null);
      const fallbackId = selectedSpecId === deletedId ? '' : selectedSpecId;
      await loadSpecsAndSuites(fallbackId);
    } catch (err: any) {
      showToast(err.response?.data?.message || 'Failed to delete OpenAPI spec', 'error');
    } finally {
      setDeletingSpec(false);
    }
  };

  if (loading) return <LoadingSpinner message="Loading OpenAPI specifications..." />;

  const selectedSpec = specs.find((s) => s.id === selectedSpecId) || null;

  return (
    <div style={{ display: 'flex', flexDirection: 'column', gap: '24px' }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '12px' }}>
        <div>
          <h1 style={{ fontSize: '24px', fontWeight: 700 }}>OpenAPI Specs & Test Generator</h1>
          <p style={{ color: 'var(--text-muted)', fontSize: '14px', marginTop: '4px' }}>
            Import OpenAPI 3.0 / 3.1 specifications (JSON/YAML) and auto-generate test cases
          </p>
        </div>

        <button
          onClick={() => setIsImportOpen(true)}
          style={{
            display: 'inline-flex',
            alignItems: 'center',
            gap: '8px',
            padding: '10px 18px',
            backgroundColor: 'var(--primary)',
            color: '#fff',
            borderRadius: 'var(--radius)',
            fontSize: '14px',
            fontWeight: 600,
          }}
        >
          <Upload size={16} /> Import OpenAPI Spec
        </button>
      </div>

      {specs.length === 0 ? (
        <EmptyState
          icon={FileJson}
          title="No OpenAPI Specifications Yet"
          description="Upload a Swagger/OpenAPI JSON or YAML file (or load our built-in Sample API spec) to automatically extract endpoints and generate test cases."
          actionText="Import Sample API Spec"
          onAction={() => {
            setFilename('sample-api.yaml');
            setRawContent(SAMPLE_API_OPENAPI_YAML);
            setIsImportOpen(true);
          }}
        />
      ) : (
        <div className="split-layout">
          {/* Specs list */}
          <div className="card" style={{ padding: '16px', display: 'flex', flexDirection: 'column', gap: '10px' }}>
            <h3 style={{ fontSize: '14px', fontWeight: 600, color: 'var(--text-muted)', textTransform: 'uppercase', letterSpacing: '0.04em' }}>
              Imported Specs ({specs.length})
            </h3>
            {specs.map((spec) => {
              const active = spec.id === selectedSpecId;
              return (
                <div
                  key={spec.id}
                  role="button"
                  tabIndex={0}
                  onClick={() => handleSelectSpec(spec.id)}
                  onKeyDown={(e) => {
                    if (e.key === 'Enter' || e.key === ' ') {
                      e.preventDefault();
                      handleSelectSpec(spec.id);
                    }
                  }}
                  style={{
                    textAlign: 'left',
                    padding: '12px',
                    borderRadius: 'var(--radius)',
                    backgroundColor: active ? 'rgba(99, 102, 241, 0.14)' : 'rgba(255,255,255,0.02)',
                    border: `1px solid ${active ? 'var(--primary)' : 'var(--border-subtle)'}`,
                    color: 'var(--text-main)',
                    display: 'flex',
                    flexDirection: 'column',
                    gap: '6px',
                    cursor: 'pointer',
                  }}
                >
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: '8px' }}>
                    <span style={{ fontWeight: 600, fontSize: '14px', flex: 1 }}>{spec.title}</span>
                    <div style={{ display: 'inline-flex', alignItems: 'center', gap: '6px', flexShrink: 0 }}>
                      <Badge variant="neutral">{spec.format}</Badge>
                      <button
                        type="button"
                        title={`Delete "${spec.title}"`}
                        aria-label={`Delete ${spec.title}`}
                        onClick={(e) => {
                          e.stopPropagation();
                          setSpecToDelete(spec);
                        }}
                        style={{
                          padding: '4px',
                          borderRadius: '6px',
                          backgroundColor: 'rgba(239, 68, 68, 0.1)',
                          color: '#f87171',
                          display: 'inline-flex',
                          alignItems: 'center',
                          justifyContent: 'center',
                        }}
                      >
                        <Trash2 size={13} />
                      </button>
                    </div>
                  </div>
                  <div style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
                    v{spec.version || '1.0'} • {spec.operationCount} endpoints
                  </div>
                  <div style={{ fontSize: '11px', color: 'var(--text-dim)' }}>{formatDateTime(spec.createdAt)}</div>
                </div>
              );
            })}
          </div>

          {/* Operations table */}
          <div className="card" style={{ padding: '20px', minWidth: 0 }}>
            {selectedSpec && (
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: '16px', flexWrap: 'wrap', gap: '12px' }}>
                <div>
                  <h2 style={{ fontSize: '18px', fontWeight: 700 }}>{selectedSpec.title}</h2>
                  <p style={{ fontSize: '13px', color: 'var(--text-muted)', marginTop: '2px' }}>
                    {operations.length} parsed operations ready for automated test generation
                  </p>
                </div>
                <div style={{ display: 'inline-flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                  <button
                    onClick={() => openGenerateModal('spec', selectedSpec.id, selectedSpec.title)}
                    style={{
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: '8px',
                      padding: '9px 16px',
                      backgroundColor: 'var(--success)',
                      color: '#fff',
                      borderRadius: 'var(--radius)',
                      fontSize: '13px',
                      fontWeight: 600,
                    }}
                  >
                    <Sparkles size={15} /> Generate All Tests
                  </button>
                  <button
                    onClick={() => setSpecToDelete(selectedSpec)}
                    style={{
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: '6px',
                      padding: '9px 14px',
                      backgroundColor: 'rgba(239, 68, 68, 0.14)',
                      color: '#f87171',
                      border: '1px solid rgba(239, 68, 68, 0.3)',
                      borderRadius: 'var(--radius)',
                      fontSize: '13px',
                      fontWeight: 600,
                    }}
                  >
                    <Trash2 size={15} /> Delete Spec
                  </button>
                </div>
              </div>
            )}

            {operations.length === 0 ? (
              <p style={{ color: 'var(--text-muted)', fontSize: '14px' }}>No operations found in this spec.</p>
            ) : (() => {
              const q = opSearch.trim().toLowerCase();
              const filteredOps = operations.filter((op) => {
                if (opMethodFilter !== 'ALL' && op.method.toUpperCase() !== opMethodFilter) return false;
                if (!q) return true;
                return (
                  op.path.toLowerCase().includes(q) ||
                  op.method.toLowerCase().includes(q) ||
                  (op.summary || '').toLowerCase().includes(q) ||
                  (op.operationId || '').toLowerCase().includes(q)
                );
              });
              const safePage = Math.min(opPage, Math.max(1, Math.ceil(filteredOps.length / opPageSize)));
              const paginatedOps = filteredOps.slice((safePage - 1) * opPageSize, safePage * opPageSize);
              return (
                <>
                  <div style={{ display: 'flex', gap: '10px', flexWrap: 'wrap', marginBottom: '12px' }}>
                    <div style={{ position: 'relative', flex: '1 1 220px', maxWidth: '340px' }}>
                      <Search size={14} color="var(--text-dim)" style={{ position: 'absolute', left: '11px', top: '10px' }} />
                      <input
                        type="text"
                        placeholder="Tìm endpoint, operationId hoặc summary..."
                        value={opSearch}
                        onChange={(e) => {
                          setOpSearch(e.target.value);
                          setOpPage(1);
                        }}
                        style={{ paddingLeft: '32px', fontSize: '13px', paddingTop: '6px', paddingBottom: '6px' }}
                      />
                    </div>
                    <select
                      value={opMethodFilter}
                      onChange={(e) => {
                        setOpMethodFilter(e.target.value);
                        setOpPage(1);
                      }}
                      style={{ width: '135px', fontSize: '13px', paddingTop: '6px', paddingBottom: '6px' }}
                    >
                      <option value="ALL">All Methods</option>
                      <option value="GET">GET</option>
                      <option value="POST">POST</option>
                      <option value="PUT">PUT</option>
                      <option value="DELETE">DELETE</option>
                      <option value="PATCH">PATCH</option>
                    </select>
                  </div>

                  {filteredOps.length === 0 ? (
                    <p style={{ color: 'var(--text-muted)', fontSize: '14px', padding: '16px 0' }}>
                      Không có endpoint nào khớp bộ lọc.
                    </p>
                  ) : (
                    <>
                      <div className="table-scroll">
                        <table>
                          <thead>
                            <tr>
                              <th>Method</th>
                              <th>Path</th>
                              <th>Summary</th>
                              <th style={{ textAlign: 'right' }}>Actions</th>
                            </tr>
                          </thead>
                          <tbody>
                            {paginatedOps.map((op) => (
                              <tr key={op.id}>
                                <td>
                                  <Badge variant={methodColor(op.method)}>{op.method}</Badge>
                                </td>
                                <td style={{ fontFamily: 'monospace', fontSize: '13px' }}>{op.path}</td>
                                <td style={{ color: 'var(--text-muted)', fontSize: '13px' }}>{op.summary || op.operationId || '—'}</td>
                                <td style={{ textAlign: 'right', whiteSpace: 'nowrap' }}>
                                  <div style={{ display: 'inline-flex', gap: '6px' }}>
                                    <button
                                      onClick={() => setInspectOp(op)}
                                      style={{
                                        padding: '5px 10px',
                                        backgroundColor: 'rgba(255,255,255,0.06)',
                                        color: 'var(--text-main)',
                                        borderRadius: '6px',
                                        fontSize: '12px',
                                        display: 'inline-flex',
                                        alignItems: 'center',
                                        gap: '4px',
                                      }}
                                    >
                                      <Eye size={13} /> Schema
                                    </button>
                                    <button
                                      onClick={() => navigate(`/projects/${projectId}/ai-suggestions?opId=${op.id}`)}
                                      title="Nhờ AI gợi ý thêm test edge-case / bảo mật cho endpoint này"
                                      style={{
                                        padding: '5px 10px',
                                        backgroundColor: 'rgba(6, 182, 212, 0.16)',
                                        color: '#22d3ee',
                                        borderRadius: '6px',
                                        fontSize: '12px',
                                        fontWeight: 600,
                                        display: 'inline-flex',
                                        alignItems: 'center',
                                        gap: '4px',
                                      }}
                                    >
                                      <Bot size={13} /> AI Suggest
                                    </button>
                                    <button
                                      onClick={() => openGenerateModal('operation', op.id, `${op.method} ${op.path}`)}
                                      style={{
                                        padding: '5px 10px',
                                        backgroundColor: 'rgba(99, 102, 241, 0.2)',
                                        color: '#a5b4fc',
                                        borderRadius: '6px',
                                        fontSize: '12px',
                                        fontWeight: 600,
                                        display: 'inline-flex',
                                        alignItems: 'center',
                                        gap: '4px',
                                      }}
                                    >
                                      <Sparkles size={13} /> Generate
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
                        totalItems={filteredOps.length}
                        pageSize={opPageSize}
                        onPageChange={setOpPage}
                        onPageSizeChange={setOpPageSize}
                      />
                    </>
                  )}
                </>
              );
            })()}
          </div>
        </div>
      )}

      {/* Import Spec Modal */}
      <Modal isOpen={isImportOpen} onClose={() => setIsImportOpen(false)} title="Import OpenAPI Specification" maxWidth="780px">
        <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          {/* Direct URL Import bar */}
          <div
            style={{
              padding: '12px 14px',
              backgroundColor: 'rgba(59, 130, 246, 0.08)',
              border: '1px solid rgba(59, 130, 246, 0.28)',
              borderRadius: 'var(--radius)',
              display: 'flex',
              flexDirection: 'column',
              gap: '8px',
            }}
          >
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '8px' }}>
              <span style={{ fontSize: '12px', fontWeight: 600, color: '#93c5fd', display: 'inline-flex', alignItems: 'center', gap: '6px' }}>
                <Globe size={14} /> Import directly from OpenAPI / Swagger URL
              </span>
              <button
                type="button"
                onClick={() => setSpecUrl('http://sample-api:8088/v3/api-docs')}
                style={{ fontSize: '11px', padding: '3px 8px', borderRadius: '6px', backgroundColor: 'rgba(255,255,255,0.08)', color: 'var(--text-main)' }}
              >
                Use Sample API URL
              </button>
            </div>
            <div style={{ display: 'flex', gap: '8px' }}>
              <input
                type="url"
                value={specUrl}
                onChange={(e) => setSpecUrl(e.target.value)}
                placeholder="http://sample-api:8088/v3/api-docs or https://petstore3.swagger.io/api/v3/openapi.json"
                style={{ flex: 1 }}
              />
              <button
                type="button"
                onClick={handleImportUrl}
                disabled={importingUrl || !specUrl.trim()}
                style={{
                  padding: '8px 14px',
                  backgroundColor: 'var(--primary)',
                  color: '#fff',
                  borderRadius: 'var(--radius)',
                  fontSize: '13px',
                  fontWeight: 600,
                  whiteSpace: 'nowrap',
                  opacity: importingUrl || !specUrl.trim() ? 0.6 : 1,
                }}
              >
                {importingUrl ? 'Fetching...' : 'Fetch URL'}
              </button>
            </div>
          </div>

        <form onSubmit={handleImport} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: '12px', flexWrap: 'wrap' }}>
            <label
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: '8px',
                padding: '8px 14px',
                backgroundColor: 'rgba(255,255,255,0.06)',
                borderRadius: 'var(--radius)',
                fontSize: '13px',
                cursor: 'pointer',
              }}
            >
              <Upload size={14} /> Choose .yaml / .yml / .json file
              <input type="file" accept=".json,.yaml,.yml" onChange={handleFileSelected} style={{ display: 'none' }} />
            </label>

            <button
              type="button"
              onClick={() => {
                setFilename('sample-api.yaml');
                setRawContent(SAMPLE_API_OPENAPI_YAML);
              }}
              style={{
                padding: '8px 14px',
                backgroundColor: 'rgba(16, 185, 129, 0.14)',
                color: '#34d399',
                borderRadius: 'var(--radius)',
                fontSize: '13px',
                fontWeight: 600,
                display: 'inline-flex',
                alignItems: 'center',
                gap: '6px',
              }}
            >
              <Layers size={14} /> Load Sample API Spec (Port 8088)
            </button>
          </div>

          <div>
            <label style={{ display: 'block', fontSize: '13px', marginBottom: '6px', color: 'var(--text-muted)' }}>
              Filename (must end with .json, .yaml, or .yml)
            </label>
            <input
              type="text"
              required
              value={filename}
              onChange={(e) => setFilename(e.target.value)}
              placeholder="openapi.yaml"
              style={{ width: '100%' }}
            />
          </div>

          <div>
            <label style={{ display: 'block', fontSize: '13px', marginBottom: '6px', color: 'var(--text-muted)' }}>
              OpenAPI 3.0 / 3.1 Specification Content
            </label>
            <textarea
              required
              rows={14}
              value={rawContent}
              onChange={(e) => setRawContent(e.target.value)}
              placeholder="Paste OpenAPI JSON or YAML here..."
              style={{ width: '100%', fontFamily: 'monospace', fontSize: '12px' }}
            />
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
            <button
              type="button"
              onClick={() => setIsImportOpen(false)}
              style={{ padding: '8px 16px', backgroundColor: 'rgba(255,255,255,0.06)', color: 'var(--text-main)', borderRadius: 'var(--radius)' }}
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={importing}
              style={{
                padding: '8px 18px',
                backgroundColor: 'var(--primary)',
                color: '#fff',
                borderRadius: 'var(--radius)',
                fontWeight: 600,
                opacity: importing ? 0.6 : 1,
              }}
            >
              {importing ? 'Parsing & Importing...' : 'Import Specification'}
            </button>
          </div>
        </form>
        </div>
      </Modal>

      {/* Generate Tests Modal */}
      <Modal
        isOpen={!!generateTarget}
        onClose={() => setGenerateTarget(null)}
        title={generateTarget ? `Auto-Generate Test Cases: ${generateTarget.label}` : 'Generate Test Cases'}
        maxWidth="540px"
      >
        <form onSubmit={handleGenerate} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
          <p style={{ fontSize: '13px', color: 'var(--text-muted)' }}>
            Automatically generates <strong>VALID, BOUNDARY, NEGATIVE, MISSING_REQUIRED, TYPE_ERROR, and AUTH</strong> test cases with Draft-7 JSON Schema & Status assertions.
          </p>

          <div style={{ display: 'flex', flexDirection: 'column', gap: '10px' }}>
            <label style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: '14px', cursor: 'pointer' }}>
              <input
                type="radio"
                checked={suiteMode === 'new'}
                onChange={() => setSuiteMode('new')}
                style={{ width: 'auto' }}
              />
              <FolderPlus size={15} /> Create a new Test Suite automatically
            </label>
            {suiteMode === 'new' && (
              <input
                type="text"
                required
                value={newSuiteName}
                onChange={(e) => setNewSuiteName(e.target.value)}
                placeholder="Suite name"
                style={{ width: '100%' }}
              />
            )}

            {suites.length > 0 && (
              <>
                <label style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: '14px', cursor: 'pointer' }}>
                  <input
                    type="radio"
                    checked={suiteMode === 'existing'}
                    onChange={() => setSuiteMode('existing')}
                    style={{ width: 'auto' }}
                  />
                  <CheckCircle2 size={15} /> Add into an existing Test Suite
                </label>
                {suiteMode === 'existing' && (
                  <select
                    value={selectedSuiteId}
                    onChange={(e) => setSelectedSuiteId(e.target.value)}
                    style={{ width: '100%' }}
                  >
                    {suites.map((s) => (
                      <option key={s.id} value={s.id}>
                        {s.name} ({s.testCaseCount} cases)
                      </option>
                    ))}
                  </select>
                )}
              </>
            )}

            <label style={{ display: 'flex', alignItems: 'center', gap: '8px', fontSize: '14px', cursor: 'pointer' }}>
              <input
                type="radio"
                checked={suiteMode === 'none'}
                onChange={() => setSuiteMode('none')}
                style={{ width: 'auto' }}
              />
              Generate into Project Test Cases only (unassigned)
            </label>
          </div>

          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '8px' }}>
            <button
              type="button"
              onClick={() => setGenerateTarget(null)}
              style={{ padding: '8px 16px', backgroundColor: 'rgba(255,255,255,0.06)', color: 'var(--text-main)', borderRadius: 'var(--radius)' }}
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={generating}
              style={{
                padding: '8px 18px',
                backgroundColor: 'var(--success)',
                color: '#fff',
                borderRadius: 'var(--radius)',
                fontWeight: 600,
                opacity: generating ? 0.6 : 1,
              }}
            >
              {generating ? 'Generating...' : 'Generate Test Cases'}
            </button>
          </div>
        </form>
      </Modal>

      {/* Inspect Schema Modal */}
      <Modal
        isOpen={!!inspectOp}
        onClose={() => setInspectOp(null)}
        title={inspectOp ? `${inspectOp.method} ${inspectOp.path}` : 'Operation Details'}
        maxWidth="800px"
      >
        {inspectOp && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
            <div>
              <h4 style={{ fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Parameters</h4>
              <pre style={{ maxHeight: '180px' }}>{JSON.stringify(inspectOp.parameters || [], null, 2)}</pre>
            </div>
            <div>
              <h4 style={{ fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Request Schema</h4>
              <pre style={{ maxHeight: '220px' }}>{JSON.stringify(inspectOp.requestSchema || null, null, 2)}</pre>
            </div>
            <div>
              <h4 style={{ fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Responses Schema</h4>
              <pre style={{ maxHeight: '220px' }}>{JSON.stringify(inspectOp.responsesSchema || {}, null, 2)}</pre>
            </div>
          </div>
        )}
      </Modal>

      {/* Delete Spec Confirmation Modal */}
      <Modal
        isOpen={!!specToDelete}
        onClose={() => !deletingSpec && setSpecToDelete(null)}
        title="Delete OpenAPI Specification"
        maxWidth="480px"
      >
        {specToDelete && (
          <div style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
            <p style={{ fontSize: '14px', lineHeight: 1.5 }}>
              Are you sure you want to delete <strong>{specToDelete.title}</strong> ({specToDelete.operationCount} endpoints)?
            </p>
            <div
              style={{
                padding: '12px 14px',
                borderRadius: 'var(--radius)',
                backgroundColor: 'rgba(239, 68, 68, 0.1)',
                border: '1px solid rgba(239, 68, 68, 0.25)',
                fontSize: '13px',
                color: '#fca5a5',
                lineHeight: 1.5,
              }}
            >
              This will permanently remove all parsed endpoints, auto-generated test cases, suite memberships, and AI suggestions linked to this spec. Past Test Run execution history will be preserved.
            </div>
            <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px' }}>
              <button
                type="button"
                disabled={deletingSpec}
                onClick={() => setSpecToDelete(null)}
                style={{
                  padding: '8px 16px',
                  backgroundColor: 'rgba(255,255,255,0.06)',
                  color: 'var(--text-main)',
                  borderRadius: 'var(--radius)',
                }}
              >
                Cancel
              </button>
              <button
                type="button"
                disabled={deletingSpec}
                onClick={handleDeleteSpec}
                style={{
                  padding: '8px 18px',
                  backgroundColor: '#ef4444',
                  color: '#fff',
                  borderRadius: 'var(--radius)',
                  fontWeight: 600,
                  opacity: deletingSpec ? 0.6 : 1,
                }}
              >
                {deletingSpec ? 'Deleting...' : 'Delete Spec'}
              </button>
            </div>
          </div>
        )}
      </Modal>
    </div>
  );
};
