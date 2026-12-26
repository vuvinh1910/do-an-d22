import { TestCase } from '../types';

export interface ChainExtractionInfo {
  variableName: string;
  source: string;
  selector: string; // $.id or headerName
}

export interface ChainConsumptionInfo {
  variableName: string;
  locations: string[]; // e.g. 'pathParams.id', 'headers.Authorization', 'body.userId'
  producerStepIndex: number | null; // 1-based step index if extracted by an earlier step in suite
  producerTestCaseId: string | null;
}

export interface SuiteChainAnalysis {
  extractionsByCaseId: Record<string, ChainExtractionInfo[]>;
  consumptionsByCaseId: Record<string, ChainConsumptionInfo[]>;
  chainVariables: string[]; // variables extracted by at least one step in this suite
  hasChain: boolean;
}

const VAR_REGEX = /\{\{([a-zA-Z0-9_.-]+)\}\}/g;
const PATH_PARAM_REGEX = /\{([a-zA-Z0-9_.-]+)\}/g;

function scanObjectForVariables(value: any, prefix: string, found: Map<string, Set<string>>) {
  if (typeof value === 'string') {
    let match: RegExpExecArray | null;
    VAR_REGEX.lastIndex = 0;
    while ((match = VAR_REGEX.exec(value)) !== null) {
      const varName = match[1];
      if (!found.has(varName)) found.set(varName, new Set());
      found.get(varName)!.add(prefix);
    }
    return;
  }
  if (Array.isArray(value)) {
    value.forEach((item, idx) => scanObjectForVariables(item, `${prefix}[${idx}]`, found));
    return;
  }
  if (value && typeof value === 'object') {
    Object.entries(value).forEach(([k, v]) => {
      const nextPrefix = prefix ? `${prefix}.${k}` : k;
      scanObjectForVariables(v, nextPrefix, found);
    });
  }
}

export function extractPathParamNames(path: string): string[] {
  if (!path) return [];
  const names: string[] = [];
  let match: RegExpExecArray | null;
  PATH_PARAM_REGEX.lastIndex = 0;
  while ((match = PATH_PARAM_REGEX.exec(path)) !== null) {
    const token = match[1];
    // Ignore {{variable}} syntax (double braces)
    const before = path[match.index - 1];
    const after = path[match.index + match[0].length];
    if (before === '{' || after === '}') continue;
    if (!names.includes(token)) names.push(token);
  }
  return names;
}

export function analyzeSuiteChains(suiteCases: TestCase[]): SuiteChainAnalysis {
  const extractionsByCaseId: Record<string, ChainExtractionInfo[]> = {};
  const consumptionsByCaseId: Record<string, ChainConsumptionInfo[]> = {};
  const producersByVar = new Map<string, { stepIndex: number; testCaseId: string }>();
  const chainVarSet = new Set<string>();

  // Pass 1: Collect all extractions (producers)
  suiteCases.forEach((tc, idx) => {
    const list: ChainExtractionInfo[] = [];
    if (Array.isArray(tc.extractionRules)) {
      tc.extractionRules.forEach((rule: any) => {
        const varName = rule?.variableName?.trim();
        if (!varName) return;
        const source = (rule.source || 'BODY').toUpperCase();
        const selector = source === 'HEADER' ? rule.headerName || 'Header' : rule.jsonPath || '$';
        list.push({ variableName: varName, source, selector });
        chainVarSet.add(varName);
        if (!producersByVar.has(varName)) {
          producersByVar.set(varName, { stepIndex: idx + 1, testCaseId: tc.id });
        }
      });
    }
    extractionsByCaseId[tc.id] = list;
  });

  // Pass 2: Scan all request templates for {{var}} usage (consumers)
  suiteCases.forEach((tc, idx) => {
    const found = new Map<string, Set<string>>();
    const req = tc.requestTemplate || {};
    if (req.path) scanObjectForVariables(req.path, 'path', found);
    if (req.pathParams) scanObjectForVariables(req.pathParams, 'pathParams', found);
    if (req.queryParams) scanObjectForVariables(req.queryParams, 'queryParams', found);
    if (req.headers) scanObjectForVariables(req.headers, 'headers', found);
    if (req.body !== undefined) scanObjectForVariables(req.body, 'body', found);

    const list: ChainConsumptionInfo[] = [];
    found.forEach((locations, varName) => {
      const producer = producersByVar.get(varName);
      // Only link to an earlier step (or same/any producer for visibility)
      list.push({
        variableName: varName,
        locations: Array.from(locations),
        producerStepIndex: producer && producer.stepIndex <= idx + 1 ? producer.stepIndex : producer?.stepIndex ?? null,
        producerTestCaseId: producer?.testCaseId ?? null,
      });
    });
    consumptionsByCaseId[tc.id] = list;
  });

  return {
    extractionsByCaseId,
    consumptionsByCaseId,
    chainVariables: Array.from(chainVarSet),
    hasChain: chainVarSet.size > 0,
  };
}

export function buildCurlCommand(requestSent: any): string {
  if (!requestSent) return '';
  const method = (requestSent.method || 'GET').toUpperCase();
  const url = requestSent.url || requestSent.path || 'http://localhost:8088/';
  const parts: string[] = [`curl -X ${method} '${url}'`];

  const headers = requestSent.headers;
  if (headers && typeof headers === 'object') {
    Object.entries(headers).forEach(([k, v]) => {
      if (v === undefined || v === null) return;
      const val = Array.isArray(v) ? v.join(', ') : String(v);
      parts.push(`  -H '${k}: ${val.replace(/'/g, "'\\''")}'`);
    });
  }

  if (requestSent.body !== undefined && requestSent.body !== null && method !== 'GET') {
    const bodyStr = typeof requestSent.body === 'string'
      ? requestSent.body
      : JSON.stringify(requestSent.body);
    if (bodyStr && bodyStr !== '{}' && bodyStr !== '""') {
      parts.push(`  -d '${bodyStr.replace(/'/g, "'\\''")}'`);
    }
  }

  return parts.join(' \\\n');
}
