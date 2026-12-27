import React, { useEffect, useState } from 'react';
import { Plus, Trash2, Code2, SlidersHorizontal, KeyRound, Wand2 } from 'lucide-react';
import { TestCase } from '../../types';
import { Modal } from './Modal';
import { Badge } from './Badge';
import { extractPathParamNames } from '../../utils/chainUtils';

interface KeyValuePair {
  key: string;
  value: string;
}

export interface TestCaseFormPayload {
  name: string;
  testType: string;
  isActive?: boolean;
  requestTemplate: {
    method: string;
    path: string;
    headers: Record<string, any>;
    pathParams: Record<string, any>;
    queryParams: Record<string, any>;
    body?: any;
  };
  assertionRules: any[];
  extractionRules: any[];
}

interface TestCaseEditorModalProps {
  isOpen: boolean;
  onClose: () => void;
  initialCase?: TestCase | null;
  title?: string;
  submitLabel?: string;
  onSubmit: (payload: TestCaseFormPayload) => Promise<void>;
}

const TEST_TYPES = ['VALID', 'BOUNDARY', 'NEGATIVE', 'MISSING_REQUIRED', 'TYPE_ERROR', 'AUTH'];
const HTTP_METHODS = ['GET', 'POST', 'PUT', 'DELETE', 'PATCH'];

function recordToPairs(obj?: Record<string, any>): KeyValuePair[] {
  if (!obj || typeof obj !== 'object') return [];
  return Object.entries(obj).map(([key, val]) => ({
    key,
    value: typeof val === 'string' ? val : JSON.stringify(val),
  }));
}

function pairsToRecord(pairs: KeyValuePair[]): Record<string, any> {
  const out: Record<string, any> = {};
  pairs.forEach(({ key, value }) => {
    const k = key.trim();
    if (!k) return;
    out[k] = value;
  });
  return out;
}

export const TestCaseEditorModal: React.FC<TestCaseEditorModalProps> = ({
  isOpen,
  onClose,
  initialCase,
  title,
  submitLabel,
  onSubmit,
}) => {
  const [editorMode, setEditorMode] = useState<'visual' | 'json'>('visual');
  const [reqSubTab, setReqSubTab] = useState<'body' | 'headers' | 'params'>('body');

  const [name, setName] = useState('');
  const [testType, setTestType] = useState('VALID');
  const [isActive, setIsActive] = useState(true);
  const [method, setMethod] = useState('GET');
  const [path, setPath] = useState('/api/v1/users');
  const [headers, setHeaders] = useState<KeyValuePair[]>([{ key: 'Content-Type', value: 'application/json' }]);
  const [pathParams, setPathParams] = useState<KeyValuePair[]>([]);
  const [queryParams, setQueryParams] = useState<KeyValuePair[]>([]);
  const [bodyText, setBodyText] = useState('');
  const [assertions, setAssertions] = useState<any[]>([{ id: 'rule-status', type: 'STATUS_CODE', expected: 200 }]);
  const [extractions, setExtractions] = useState<any[]>([]);

  // Raw JSON fallback state
  const [rawReqJson, setRawReqJson] = useState('{}');
  const [rawAssertJson, setRawAssertJson] = useState('[]');
  const [rawExtractJson, setRawExtractJson] = useState('[]');

  const [errorMsg, setErrorMsg] = useState('');
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    if (!isOpen) return;
    setErrorMsg('');
    setEditorMode('visual');
    if (initialCase) {
      const req = initialCase.requestTemplate || { method: 'GET', path: '/' };
      setName(initialCase.name || '');
      setTestType(initialCase.testType || 'VALID');
      setIsActive(initialCase.isActive !== false);
      setMethod((req.method || 'GET').toUpperCase());
      setPath(req.path || '/');
      setHeaders(recordToPairs(req.headers));
      setPathParams(recordToPairs(req.pathParams));
      setQueryParams(recordToPairs(req.queryParams));
      setBodyText(req.body !== undefined && req.body !== null ? JSON.stringify(req.body, null, 2) : '');
      setAssertions(Array.isArray(initialCase.assertionRules) ? initialCase.assertionRules : []);
      setExtractions(Array.isArray(initialCase.extractionRules) ? initialCase.extractionRules : []);
      setRawReqJson(JSON.stringify(req, null, 2));
      setRawAssertJson(JSON.stringify(initialCase.assertionRules || [], null, 2));
      setRawExtractJson(JSON.stringify(initialCase.extractionRules || [], null, 2));
      setReqSubTab(req.body !== undefined && req.body !== null ? 'body' : 'headers');
    } else {
      setName('');
      setTestType('VALID');
      setIsActive(true);
      setMethod('GET');
      setPath('/api/v1/users');
      setHeaders([{ key: 'Content-Type', value: 'application/json' }]);
      setPathParams([]);
      setQueryParams([]);
      setBodyText('');
      setAssertions([{ id: 'rule-status', type: 'STATUS_CODE', expected: 200 }]);
      setExtractions([]);
      setReqSubTab('headers');
    }
  }, [isOpen, initialCase]);

  // Auto-detect {param} in path and offer quick sync
  const detectedPathParams = extractPathParamNames(path);

  const buildPayloadFromVisual = (): TestCaseFormPayload => {
    let parsedBody: any = undefined;
    if (method !== 'GET' && method !== 'DELETE' && bodyText.trim()) {
      parsedBody = JSON.parse(bodyText);
    }
    const cleanAssertions = assertions.map((a, idx) => {
      const base: any = { id: a.id || `rule-${idx + 1}`, type: a.type };
      if (a.type === 'STATUS_CODE') {
        base.expected = Number(a.expected ?? 200);
      } else if (a.type === 'RESPONSE_TIME') {
        base.expected = Number(a.expected ?? 1500);
      } else if (a.type === 'HEADER') {
        base.headerName = a.headerName || 'Content-Type';
        base.operator = a.operator || 'CONTAINS';
        if (base.operator !== 'NOT_NULL') base.expected = a.expected ?? '';
      } else if (a.type === 'JSON_PATH') {
        base.jsonPath = a.jsonPath || '$.id';
        base.operator = a.operator || 'NOT_NULL';
        if (base.operator !== 'NOT_NULL' && base.operator !== 'EXISTS') {
          base.expected = a.expected ?? '';
        }
      } else if (a.type === 'JSON_SCHEMA') {
        base.schema = typeof a.schema === 'string' ? JSON.parse(a.schema) : (a.schema || { type: 'object' });
      }
      return base;
    });

    const cleanExtractions = extractions
      .filter((ex) => ex.variableName && ex.variableName.trim())
      .map((ex) =>
        ex.source === 'HEADER'
          ? { variableName: ex.variableName.trim(), source: 'HEADER', headerName: (ex.headerName || '').trim() }
          : { variableName: ex.variableName.trim(), source: 'BODY', jsonPath: (ex.jsonPath || '$.id').trim() }
      );

    return {
      name: name.trim(),
      testType,
      isActive,
      requestTemplate: {
        method,
        path: path.trim() || '/',
        headers: pairsToRecord(headers),
        pathParams: pairsToRecord(pathParams),
        queryParams: pairsToRecord(queryParams),
        ...(parsedBody !== undefined ? { body: parsedBody } : {}),
      },
      assertionRules: cleanAssertions,
      extractionRules: cleanExtractions,
    };
  };

  const switchMode = (nextMode: 'visual' | 'json') => {
    setErrorMsg('');
    if (nextMode === 'json' && editorMode === 'visual') {
      try {
        const p = buildPayloadFromVisual();
        setRawReqJson(JSON.stringify(p.requestTemplate, null, 2));
        setRawAssertJson(JSON.stringify(p.assertionRules, null, 2));
        setRawExtractJson(JSON.stringify(p.extractionRules, null, 2));
        setEditorMode('json');
      } catch (err: any) {
        setErrorMsg('JSON Body hoặc Schema hiện chưa hợp lệ: ' + err.message);
      }
    } else if (nextMode === 'visual' && editorMode === 'json') {
      try {
        const req = JSON.parse(rawReqJson);
        const asrt = JSON.parse(rawAssertJson || '[]');
        const ext = JSON.parse(rawExtractJson || '[]');
        setMethod((req.method || 'GET').toUpperCase());
        setPath(req.path || '/');
        setHeaders(recordToPairs(req.headers));
        setPathParams(recordToPairs(req.pathParams));
        setQueryParams(recordToPairs(req.queryParams));
        setBodyText(req.body !== undefined && req.body !== null ? JSON.stringify(req.body, null, 2) : '');
        setAssertions(Array.isArray(asrt) ? asrt : []);
        setExtractions(Array.isArray(ext) ? ext : []);
        setEditorMode('visual');
      } catch (err: any) {
        setErrorMsg('Raw JSON có lỗi cú pháp, hãy sửa trước khi chuyển về Visual: ' + err.message);
      }
    }
  };

  const handleFormatBody = () => {
    if (!bodyText.trim()) return;
    try {
      setBodyText(JSON.stringify(JSON.parse(bodyText), null, 2));
      setErrorMsg('');
    } catch (err: any) {
      setErrorMsg('Request Body không phải JSON hợp lệ: ' + err.message);
    }
  };

  const handleAddBearerHeader = () => {
    if (headers.some((h) => h.key.toLowerCase() === 'authorization')) return;
    setHeaders([...headers, { key: 'Authorization', value: 'Bearer {{auth_token}}' }]);
    setReqSubTab('headers');
  };

  const syncDetectedPathParams = () => {
    const existing = new Set(pathParams.map((p) => p.key));
    const added = detectedPathParams
      .filter((k) => !existing.has(k))
      .map((k) => ({ key: k, value: `{{${k}}}` }));
    if (added.length > 0) {
      setPathParams([...pathParams, ...added]);
      setReqSubTab('params');
    }
  };

  const handleFormSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg('');
    if (!name.trim()) {
      setErrorMsg('Vui lòng nhập tên Test Case.');
      return;
    }

    let payload: TestCaseFormPayload;
    try {
      if (editorMode === 'visual') {
        payload = buildPayloadFromVisual();
      } else {
        payload = {
          name: name.trim(),
          testType,
          isActive,
          requestTemplate: JSON.parse(rawReqJson),
          assertionRules: JSON.parse(rawAssertJson || '[]'),
          extractionRules: JSON.parse(rawExtractJson || '[]'),
        };
      }
    } catch (err: any) {
      setErrorMsg('Dữ liệu JSON không hợp lệ: ' + err.message);
      return;
    }

    setSaving(true);
    try {
      await onSubmit(payload);
      onClose();
    } catch (err: any) {
      setErrorMsg(err?.response?.data?.message || err?.message || 'Không thể lưu Test Case');
    } finally {
      setSaving(false);
    }
  };

  const modalTitle = title || (initialCase ? 'Chỉnh sửa Test Case' : 'Tạo Test Case mới');
  const btnText = submitLabel || (initialCase ? 'Lưu thay đổi' : 'Tạo Test Case');

  return (
    <Modal isOpen={isOpen} onClose={onClose} title={modalTitle} maxWidth="840px">
      <form onSubmit={handleFormSubmit} style={{ display: 'flex', flexDirection: 'column', gap: '16px' }}>
        {/* Mode Switcher */}
        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: '8px' }}>
          <span style={{ fontSize: '12px', color: 'var(--text-muted)' }}>
            Dùng giao diện trực quan hoặc chuyển sang JSON nâng cao bất cứ lúc nào.
          </span>
          <div style={{ display: 'inline-flex', backgroundColor: 'var(--bg-input)', padding: '3px', borderRadius: '8px', border: '1px solid var(--border-color)' }}>
            <button
              type="button"
              onClick={() => switchMode('visual')}
              style={{
                display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '5px 12px', borderRadius: '6px', fontSize: '12px', fontWeight: 600,
                backgroundColor: editorMode === 'visual' ? 'var(--primary)' : 'transparent',
                color: editorMode === 'visual' ? '#fff' : 'var(--text-muted)',
              }}
            >
              <SlidersHorizontal size={13} /> Trực quan (Visual)
            </button>
            <button
              type="button"
              onClick={() => switchMode('json')}
              style={{
                display: 'inline-flex', alignItems: 'center', gap: '6px', padding: '5px 12px', borderRadius: '6px', fontSize: '12px', fontWeight: 600,
                backgroundColor: editorMode === 'json' ? 'var(--primary)' : 'transparent',
                color: editorMode === 'json' ? '#fff' : 'var(--text-muted)',
              }}
            >
              <Code2 size={13} /> JSON nâng cao
            </button>
          </div>
        </div>

        {errorMsg && (
          <div style={{ padding: '10px 14px', borderRadius: 'var(--radius)', backgroundColor: 'var(--danger-bg)', border: '1px solid rgba(239,68,68,0.4)', color: '#fca5a5', fontSize: '13px' }}>
            {errorMsg}
          </div>
        )}

        {/* Basic Info */}
        <div style={{ display: 'grid', gridTemplateColumns: '1fr 180px', gap: '12px' }}>
          <div>
            <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '4px' }}>
              Tên Test Case *
            </label>
            <input
              type="text"
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="VD: [VALID] Tạo người dùng trả về 201"
              required
            />
          </div>
          <div>
            <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '4px' }}>
              Loại kiểm thử (Test Type)
            </label>
            <select value={testType} onChange={(e) => setTestType(e.target.value)}>
              {TEST_TYPES.map((t) => (
                <option key={t} value={t}>{t}</option>
              ))}
            </select>
          </div>
        </div>

        {initialCase && (
          <label style={{ display: 'inline-flex', alignItems: 'center', gap: '8px', fontSize: '13px', cursor: 'pointer', width: 'fit-content' }}>
            <input
              type="checkbox"
              checked={isActive}
              onChange={(e) => setIsActive(e.target.checked)}
              style={{ width: 'auto' }}
            />
            <span>Active (chạy trong Test Suite)</span>
          </label>
        )}

        {editorMode === 'visual' ? (
          <>
            {/* Endpoint Bar */}
            <div style={{ display: 'grid', gridTemplateColumns: '130px 1fr', gap: '10px', alignItems: 'end' }}>
              <div>
                <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '4px' }}>
                  Phương thức
                </label>
                <select value={method} onChange={(e) => setMethod(e.target.value)}>
                  {HTTP_METHODS.map((m) => (
                    <option key={m} value={m}>{m}</option>
                  ))}
                </select>
              </div>
              <div>
                <label style={{ display: 'block', fontSize: '12px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '4px' }}>
                  Đường dẫn API (Path) * <span style={{ fontWeight: 400, color: 'var(--text-dim)' }}>(hỗ trợ {'{id}'} và {'{{variable}}'})</span>
                </label>
                <input
                  type="text"
                  value={path}
                  onChange={(e) => setPath(e.target.value)}
                  placeholder="/api/v1/users/{id}"
                  required
                />
              </div>
            </div>

            {detectedPathParams.length > 0 && (
              <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '8px', padding: '8px 12px', borderRadius: '8px', backgroundColor: 'rgba(59,130,246,0.08)', border: '1px solid rgba(59,130,246,0.25)', fontSize: '12px' }}>
                <span style={{ color: '#93c5fd' }}>
                  Phát hiện Path Param trong đường dẫn: {detectedPathParams.map((p) => `{${p}}`).join(', ')}
                </span>
                <button
                  type="button"
                  onClick={syncDetectedPathParams}
                  style={{ padding: '4px 10px', borderRadius: '6px', backgroundColor: 'rgba(59,130,246,0.2)', color: '#bfdbfe', fontSize: '11px', fontWeight: 600 }}
                >
                  + Thêm vào Path Params
                </button>
              </div>
            )}

            {/* Request Sub-tabs */}
            <div style={{ border: '1px solid var(--border-color)', borderRadius: 'var(--radius)', overflow: 'hidden' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', padding: '8px 12px', backgroundColor: 'rgba(17,28,51,0.7)', borderBottom: '1px solid var(--border-color)', flexWrap: 'wrap', gap: '8px' }}>
                <div style={{ display: 'flex', gap: '6px' }}>
                  {(['headers', 'params', 'body'] as const).map((tab) => (
                    <button
                      key={tab}
                      type="button"
                      onClick={() => setReqSubTab(tab)}
                      style={{
                        padding: '5px 12px',
                        borderRadius: '6px',
                        fontSize: '12px',
                        fontWeight: 600,
                        backgroundColor: reqSubTab === tab ? 'var(--primary)' : 'rgba(255,255,255,0.04)',
                        color: reqSubTab === tab ? '#fff' : 'var(--text-muted)',
                      }}
                    >
                      {tab === 'headers' && `Headers (${headers.length})`}
                      {tab === 'params' && `Path & Query (${pathParams.length + queryParams.length})`}
                      {tab === 'body' && 'JSON Body'}
                    </button>
                  ))}
                </div>

                <div style={{ display: 'flex', gap: '6px' }}>
                  <button
                    type="button"
                    onClick={handleAddBearerHeader}
                    style={{ display: 'inline-flex', alignItems: 'center', gap: '4px', padding: '4px 10px', borderRadius: '6px', fontSize: '11px', fontWeight: 600, backgroundColor: 'rgba(245,158,11,0.14)', color: '#fbbf24' }}
                  >
                    <KeyRound size={12} /> + Bearer Token
                  </button>
                </div>
              </div>

              <div style={{ padding: '12px' }}>
                {reqSubTab === 'headers' && (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                    {headers.map((h, i) => (
                      <div key={i} style={{ display: 'grid', gridTemplateColumns: '1fr 1.5fr auto', gap: '8px' }}>
                        <input
                          placeholder="Header Name (e.g. Authorization)"
                          value={h.key}
                          onChange={(e) => {
                            const next = [...headers];
                            next[i] = { ...next[i], key: e.target.value };
                            setHeaders(next);
                          }}
                        />
                        <input
                          placeholder="Value (e.g. Bearer {{auth_token}})"
                          value={h.value}
                          onChange={(e) => {
                            const next = [...headers];
                            next[i] = { ...next[i], value: e.target.value };
                            setHeaders(next);
                          }}
                        />
                        <button
                          type="button"
                          onClick={() => setHeaders(headers.filter((_, idx) => idx !== i))}
                          style={{ padding: '6px 8px', backgroundColor: 'rgba(239,68,68,0.12)', color: '#f87171', borderRadius: '6px' }}
                        >
                          <Trash2 size={14} />
                        </button>
                      </div>
                    ))}
                    <button
                      type="button"
                      onClick={() => setHeaders([...headers, { key: '', value: '' }])}
                      style={{ alignSelf: 'flex-start', display: 'inline-flex', alignItems: 'center', gap: '5px', padding: '5px 10px', borderRadius: '6px', fontSize: '12px', backgroundColor: 'rgba(255,255,255,0.06)', color: 'var(--text-main)' }}
                    >
                      <Plus size={13} /> Add Header
                    </button>
                  </div>
                )}

                {reqSubTab === 'params' && (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
                    <div>
                      <div style={{ fontSize: '12px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
                        Path Params (thay cho {'{param}'} trong URL)
                      </div>
                      <div style={{ display: 'flex', flexDirection: 'column', gap: '6px' }}>
                        {pathParams.map((p, i) => (
                          <div key={i} style={{ display: 'grid', gridTemplateColumns: '1fr 1.5fr auto', gap: '8px' }}>
                            <input
                              placeholder="id"
                              value={p.key}
                              onChange={(e) => {
                                const next = [...pathParams];
                                next[i] = { ...next[i], key: e.target.value };
                                setPathParams(next);
                              }}
                            />
                            <input
                              placeholder="{{createdId}} hoặc 123"
                              value={p.value}
                              onChange={(e) => {
                                const next = [...pathParams];
                                next[i] = { ...next[i], value: e.target.value };
                                setPathParams(next);
                              }}
                            />
                            <button
                              type="button"
                              onClick={() => setPathParams(pathParams.filter((_, idx) => idx !== i))}
                              style={{ padding: '6px 8px', backgroundColor: 'rgba(239,68,68,0.12)', color: '#f87171', borderRadius: '6px' }}
                            >
                              <Trash2 size={14} />
                            </button>
                          </div>
                        ))}
                        <button
                          type="button"
                          onClick={() => setPathParams([...pathParams, { key: '', value: '' }])}
                          style={{ alignSelf: 'flex-start', display: 'inline-flex', alignItems: 'center', gap: '5px', padding: '4px 10px', borderRadius: '6px', fontSize: '12px', backgroundColor: 'rgba(255,255,255,0.06)', color: 'var(--text-main)' }}
                        >
                          <Plus size={13} /> Add Path Param
                        </button>
                      </div>
                    </div>

                    <div style={{ borderTop: '1px solid var(--border-subtle)', paddingTop: '10px' }}>
                      <div style={{ fontSize: '12px', fontWeight: 600, color: 'var(--text-muted)', marginBottom: '6px' }}>
                        Query Params (?page=1&amp;limit=10)
                      </div>
                      <div style={{ display: 'flex', flexDirection: 'column', gap: '6px' }}>
                        {queryParams.map((q, i) => (
                          <div key={i} style={{ display: 'grid', gridTemplateColumns: '1fr 1.5fr auto', gap: '8px' }}>
                            <input
                              placeholder="page"
                              value={q.key}
                              onChange={(e) => {
                                const next = [...queryParams];
                                next[i] = { ...next[i], key: e.target.value };
                                setQueryParams(next);
                              }}
                            />
                            <input
                              placeholder="1"
                              value={q.value}
                              onChange={(e) => {
                                const next = [...queryParams];
                                next[i] = { ...next[i], value: e.target.value };
                                setQueryParams(next);
                              }}
                            />
                            <button
                              type="button"
                              onClick={() => setQueryParams(queryParams.filter((_, idx) => idx !== i))}
                              style={{ padding: '6px 8px', backgroundColor: 'rgba(239,68,68,0.12)', color: '#f87171', borderRadius: '6px' }}
                            >
                              <Trash2 size={14} />
                            </button>
                          </div>
                        ))}
                        <button
                          type="button"
                          onClick={() => setQueryParams([...queryParams, { key: '', value: '' }])}
                          style={{ alignSelf: 'flex-start', display: 'inline-flex', alignItems: 'center', gap: '5px', padding: '4px 10px', borderRadius: '6px', fontSize: '12px', backgroundColor: 'rgba(255,255,255,0.06)', color: 'var(--text-main)' }}
                        >
                          <Plus size={13} /> Add Query Param
                        </button>
                      </div>
                    </div>
                  </div>
                )}

                {reqSubTab === 'body' && (
                  <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                    {method === 'GET' || method === 'DELETE' ? (
                      <div style={{ fontSize: '12px', color: 'var(--text-dim)', padding: '8px 0' }}>
                        Phương thức <strong>{method}</strong> thường không gửi JSON Body.
                      </div>
                    ) : (
                      <>
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                          <span style={{ fontSize: '12px', color: 'var(--text-muted)' }}>JSON Body (hỗ trợ biến {'{{var}}'})</span>
                          <button
                            type="button"
                            onClick={handleFormatBody}
                            style={{ display: 'inline-flex', alignItems: 'center', gap: '4px', padding: '4px 10px', borderRadius: '6px', fontSize: '11px', backgroundColor: 'rgba(255,255,255,0.06)', color: 'var(--text-main)' }}
                          >
                            <Wand2 size={12} /> Format JSON
                          </button>
                        </div>
                        <textarea
                          rows={5}
                          value={bodyText}
                          onChange={(e) => setBodyText(e.target.value)}
                          placeholder='{"username": "demo", "age": 22}'
                          style={{ fontFamily: 'monospace', fontSize: '12px' }}
                        />
                      </>
                    )}
                  </div>
                )}
              </div>
            </div>

            {/* Assertion Rules Builder */}
            <div style={{ border: '1px solid var(--border-color)', borderRadius: 'var(--radius)', padding: '12px', display: 'flex', flexDirection: 'column', gap: '10px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
                  <span style={{ fontSize: '13px', fontWeight: 600 }}>Assertion Rules (Tiêu chí chấm Đạt/Lỗi)</span>
                  <Badge variant="info">{assertions.length}</Badge>
                </div>
                <button
                  type="button"
                  onClick={() => setAssertions([...assertions, { id: `rule-${Date.now()}`, type: 'JSON_PATH', jsonPath: '$.id', operator: 'NOT_NULL' }])}
                  style={{ display: 'inline-flex', alignItems: 'center', gap: '5px', padding: '5px 10px', borderRadius: '6px', fontSize: '12px', backgroundColor: 'rgba(16,185,129,0.15)', color: '#34d399', fontWeight: 600 }}
                >
                  <Plus size={13} /> Add Assertion
                </button>
              </div>

              {assertions.length === 0 ? (
                <div style={{ fontSize: '12px', color: 'var(--text-dim)' }}>Chưa có quy tắc nào. Bấm "+ Add Assertion" để thêm.</div>
              ) : (
                <div style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                  {assertions.map((a, idx) => (
                    <div
                      key={a.id || idx}
                      style={{ display: 'grid', gridTemplateColumns: '155px 1fr auto', gap: '8px', alignItems: 'center', padding: '8px', borderRadius: '8px', backgroundColor: 'rgba(0,0,0,0.2)', border: '1px solid var(--border-subtle)' }}
                    >
                      <select
                        value={a.type || 'STATUS_CODE'}
                        onChange={(e) => {
                          const next = [...assertions];
                          const t = e.target.value;
                          if (t === 'STATUS_CODE') next[idx] = { id: a.id, type: t, expected: 200 };
                          else if (t === 'RESPONSE_TIME') next[idx] = { id: a.id, type: t, expected: 1500 };
                          else if (t === 'HEADER') next[idx] = { id: a.id, type: t, headerName: 'Content-Type', operator: 'CONTAINS', expected: 'application/json' };
                          else if (t === 'JSON_PATH') next[idx] = { id: a.id, type: t, jsonPath: '$.id', operator: 'NOT_NULL', expected: '' };
                          else next[idx] = { id: a.id, type: 'JSON_SCHEMA', schema: { type: 'object' } };
                          setAssertions(next);
                        }}
                      >
                        <option value="STATUS_CODE">STATUS_CODE</option>
                        <option value="RESPONSE_TIME">RESPONSE_TIME</option>
                        <option value="HEADER">HEADER</option>
                        <option value="JSON_PATH">JSON_PATH</option>
                        <option value="JSON_SCHEMA">JSON_SCHEMA</option>
                      </select>

                      <div style={{ display: 'flex', gap: '6px', flexWrap: 'wrap' }}>
                        {a.type === 'STATUS_CODE' && (
                          <input
                            type="number"
                            value={a.expected ?? 200}
                            onChange={(e) => {
                              const next = [...assertions];
                              next[idx] = { ...a, expected: Number(e.target.value) };
                              setAssertions(next);
                            }}
                            placeholder="Expected HTTP code (200, 201, 400...)"
                          />
                        )}
                        {a.type === 'RESPONSE_TIME' && (
                          <input
                            type="number"
                            value={a.expected ?? 1500}
                            onChange={(e) => {
                              const next = [...assertions];
                              next[idx] = { ...a, expected: Number(e.target.value) };
                              setAssertions(next);
                            }}
                            placeholder="Max response time (ms)"
                          />
                        )}
                        {a.type === 'HEADER' && (
                          <>
                            <input
                              style={{ flex: '1 1 120px' }}
                              placeholder="Header Name"
                              value={a.headerName || ''}
                              onChange={(e) => {
                                const next = [...assertions];
                                next[idx] = { ...a, headerName: e.target.value };
                                setAssertions(next);
                              }}
                            />
                            <select
                              style={{ width: '115px' }}
                              value={a.operator || 'CONTAINS'}
                              onChange={(e) => {
                                const next = [...assertions];
                                next[idx] = { ...a, operator: e.target.value };
                                setAssertions(next);
                              }}
                            >
                              <option value="EQUALS">EQUALS</option>
                              <option value="CONTAINS">CONTAINS</option>
                              <option value="NOT_NULL">NOT_NULL</option>
                            </select>
                            {a.operator !== 'NOT_NULL' && (
                              <input
                                style={{ flex: '1 1 120px' }}
                                placeholder="Expected value"
                                value={a.expected ?? ''}
                                onChange={(e) => {
                                  const next = [...assertions];
                                  next[idx] = { ...a, expected: e.target.value };
                                  setAssertions(next);
                                }}
                              />
                            )}
                          </>
                        )}
                        {a.type === 'JSON_PATH' && (
                          <>
                            <input
                              style={{ flex: '1 1 110px' }}
                              placeholder="$.id"
                              value={a.jsonPath || ''}
                              onChange={(e) => {
                                const next = [...assertions];
                                next[idx] = { ...a, jsonPath: e.target.value };
                                setAssertions(next);
                              }}
                            />
                            <select
                              style={{ width: '115px' }}
                              value={a.operator || 'NOT_NULL'}
                              onChange={(e) => {
                                const next = [...assertions];
                                next[idx] = { ...a, operator: e.target.value };
                                setAssertions(next);
                              }}
                            >
                              <option value="NOT_NULL">NOT_NULL</option>
                              <option value="EXISTS">EXISTS</option>
                              <option value="EQUALS">EQUALS</option>
                              <option value="CONTAINS">CONTAINS</option>
                              <option value="REGEX">REGEX</option>
                            </select>
                            {a.operator !== 'NOT_NULL' && a.operator !== 'EXISTS' && (
                              <input
                                style={{ flex: '1 1 110px' }}
                                placeholder="Expected value"
                                value={a.expected ?? ''}
                                onChange={(e) => {
                                  const next = [...assertions];
                                  next[idx] = { ...a, expected: e.target.value };
                                  setAssertions(next);
                                }}
                              />
                            )}
                          </>
                        )}
                        {a.type === 'JSON_SCHEMA' && (
                          <input
                            placeholder='{"type":"object","required":["id"]}'
                            value={typeof a.schema === 'string' ? a.schema : JSON.stringify(a.schema || {})}
                            onChange={(e) => {
                              const next = [...assertions];
                              next[idx] = { ...a, schema: e.target.value };
                              setAssertions(next);
                            }}
                            style={{ fontFamily: 'monospace', fontSize: '12px' }}
                          />
                        )}
                      </div>

                      <button
                        type="button"
                        onClick={() => setAssertions(assertions.filter((_, i) => i !== idx))}
                        style={{ padding: '6px 8px', backgroundColor: 'rgba(239,68,68,0.12)', color: '#f87171', borderRadius: '6px' }}
                      >
                        <Trash2 size={14} />
                      </button>
                    </div>
                  ))}
                </div>
              )}
            </div>

            {/* Extraction Rules (Chaining) */}
            <div style={{ border: '1px solid var(--border-color)', borderRadius: 'var(--radius)', padding: '12px', display: 'flex', flexDirection: 'column', gap: '8px' }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                <span style={{ fontSize: '13px', fontWeight: 600 }}>Extraction Rules (Trích biến nối chuỗi cho bước sau)</span>
                <button
                  type="button"
                  onClick={() => setExtractions([...extractions, { variableName: 'createdId', source: 'BODY', jsonPath: '$.id' }])}
                  style={{ display: 'inline-flex', alignItems: 'center', gap: '5px', padding: '5px 10px', borderRadius: '6px', fontSize: '12px', backgroundColor: 'rgba(99,102,241,0.18)', color: '#a5b4fc', fontWeight: 600 }}
                >
                  <Plus size={13} /> Add Extraction
                </button>
              </div>
              {extractions.length === 0 ? (
                <div style={{ fontSize: '12px', color: 'var(--text-dim)' }}>
                  (Tùy chọn) Trích giá trị từ Response vào biến <code>{'{{var}}'}</code> để bước sau trong Suite sử dụng.
                </div>
              ) : (
                extractions.map((ex, idx) => (
                  <div key={idx} style={{ display: 'grid', gridTemplateColumns: '1fr 110px 1fr auto', gap: '8px' }}>
                    <input
                      placeholder="Variable Name (e.g. createdId)"
                      value={ex.variableName || ''}
                      onChange={(e) => {
                        const next = [...extractions];
                        next[idx] = { ...ex, variableName: e.target.value };
                        setExtractions(next);
                      }}
                    />
                    <select
                      value={ex.source || 'BODY'}
                      onChange={(e) => {
                        const next = [...extractions];
                        next[idx] = { ...ex, source: e.target.value };
                        setExtractions(next);
                      }}
                    >
                      <option value="BODY">BODY</option>
                      <option value="HEADER">HEADER</option>
                    </select>
                    <input
                      placeholder={ex.source === 'HEADER' ? 'Header Name (e.g. X-Token)' : 'JSONPath (e.g. $.id)'}
                      value={ex.source === 'HEADER' ? (ex.headerName || '') : (ex.jsonPath || '')}
                      onChange={(e) => {
                        const next = [...extractions];
                        next[idx] = ex.source === 'HEADER'
                          ? { ...ex, headerName: e.target.value }
                          : { ...ex, jsonPath: e.target.value };
                        setExtractions(next);
                      }}
                    />
                    <button
                      type="button"
                      onClick={() => setExtractions(extractions.filter((_, i) => i !== idx))}
                      style={{ padding: '6px 8px', backgroundColor: 'rgba(239,68,68,0.12)', color: '#f87171', borderRadius: '6px' }}
                    >
                      <Trash2 size={14} />
                    </button>
                  </div>
                ))
              )}
            </div>
          </>
        ) : (
          /* Advanced JSON Mode */
          <div style={{ display: 'flex', flexDirection: 'column', gap: '12px' }}>
            <div>
              <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
                Request Template (JSON)
              </label>
              <textarea rows={7} value={rawReqJson} onChange={(e) => setRawReqJson(e.target.value)} style={{ fontFamily: 'monospace', fontSize: '12px' }} required />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
                Assertion Rules (JSON Array)
              </label>
              <textarea rows={5} value={rawAssertJson} onChange={(e) => setRawAssertJson(e.target.value)} style={{ fontFamily: 'monospace', fontSize: '12px' }} required />
            </div>
            <div>
              <label style={{ display: 'block', fontSize: '12px', color: 'var(--text-muted)', marginBottom: '4px' }}>
                Extraction Rules (JSON Array)
              </label>
              <textarea rows={3} value={rawExtractJson} onChange={(e) => setRawExtractJson(e.target.value)} style={{ fontFamily: 'monospace', fontSize: '12px' }} />
            </div>
          </div>
        )}

        <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '10px', marginTop: '4px', paddingTop: '12px', borderTop: '1px solid var(--border-subtle)' }}>
          <button
            type="button"
            onClick={onClose}
            style={{ padding: '8px 16px', backgroundColor: 'transparent', color: 'var(--text-muted)', border: '1px solid var(--border-color)', borderRadius: 'var(--radius)' }}
          >
            Hủy
          </button>
          <button
            type="submit"
            disabled={saving}
            style={{ padding: '8px 18px', backgroundColor: 'var(--primary)', color: '#fff', borderRadius: 'var(--radius)', fontWeight: 600 }}
          >
            {saving ? 'Đang lưu...' : btnText}
          </button>
        </div>
      </form>
    </Modal>
  );
};
