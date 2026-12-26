// Common API Response wrapper
export interface ApiResponse<T> {
  success: boolean;
  message?: string;
  data: T;
  timestamp: string;
}

// User & Auth
export type AccountStatus = 'ACTIVE' | 'LOCKED' | 'DISABLED';

export interface User {
  id: string;
  email: string;
  fullName: string;
  role: string;
  status?: AccountStatus | string;
  createdAt?: string;
}

export interface AuthResponse {
  token: string;
  tokenType: string;
  user: User;
}

// Project
export interface Project {
  id: string;
  name: string;
  description?: string;
  createdBy: string;
  createdAt: string;
  updatedAt?: string;
  totalEnvironments: number;
  totalSuites: number;
  totalTestCases: number;
  totalRuns: number;
}

// Environment & Variables
export interface Environment {
  id: string;
  projectId: string;
  name: string;
  baseUrl: string;
  isDefault: boolean;
  isActive: boolean;
  createdAt: string;
  updatedAt?: string;
  totalVariables: number;
}

export interface EnvironmentVariable {
  id: string;
  environmentId: string;
  key: string;
  value: string;
  isSecret: boolean;
  createdAt: string;
  updatedAt?: string;
}

// Test Suite
export interface TestSuite {
  id: string;
  projectId: string;
  name: string;
  description?: string;
  testCaseCount: number;
  createdAt: string;
  updatedAt?: string;
}

// Test Case
export interface TestCase {
  id: string;
  projectId?: string;
  suiteId?: string;
  operationId?: string;
  name: string;
  testType: string; // VALID, BOUNDARY, NEGATIVE, MISSING_REQUIRED, TYPE_ERROR, AUTH
  requestTemplate: {
    method: string;
    path: string;
    headers?: Record<string, any>;
    pathParams?: Record<string, any>;
    queryParams?: Record<string, any>;
    body?: any;
  };
  assertionRules: any[];
  extractionRules?: any[];
  orderIndex: number;
  isActive: boolean;
  createdAt: string;
  updatedAt?: string;
}

// Test Run
export type TestRunStatus = 'QUEUED' | 'RUNNING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';

export interface TestRun {
  id: string;
  projectId: string;
  projectName: string;
  environmentId: string;
  environmentName: string;
  suiteId: string;
  suiteName: string;
  status: TestRunStatus;
  totalTests: number;
  passedTests: number;
  failedTests: number;
  skippedTests: number;
  passRate: number;
  startedAt?: string;
  finishedAt?: string;
  durationMs: number;
  createdAt: string;
}

export interface TestRunCreateRequest {
  projectId: string;
  suiteId: string;
  environmentId: string;
  timeoutMs?: number;
  maxRetries?: number;
  concurrency?: number;
  stopOnFirstFailure?: boolean;
}

// Test Result
export type TestResultStatus = 'PASSED' | 'FAILED' | 'ERROR' | 'SKIPPED';

export interface AssertionResult {
  ruleId?: string;
  type?: string;
  passed: boolean;
  expected?: any;
  actual?: any;
  message?: string;
}

export interface TestResult {
  id: string;
  testRunId: string;
  testCaseId?: string;
  testCaseName?: string;
  testType?: string;
  status: TestResultStatus;
  httpStatus?: number;
  responseTimeMs?: number;
  requestSent?: any;
  responseReceived?: any;
  assertionDetails?: AssertionResult[];
  errorMessage?: string;
  createdAt: string;
}

export interface TestRunResultsResponse {
  runId: string;
  status: TestRunStatus;
  total: number;
  passed: number;
  failed: number;
  skipped: number;
  passRate: number;
  durationMs: number;
  results: TestResult[];
}

// Dashboard
export interface RecentRun {
  id: string;
  suiteName: string;
  environmentName: string;
  status: TestRunStatus;
  total: number;
  passed: number;
  failed: number;
  passRate: number;
  createdAt: string;
}

export interface DashboardMetrics {
  totalTestCases: number;
  totalRuns: number;
  passedTests: number;
  failedTests: number;
  passRate: number;
  averageExecutionTime: number;
  recentRuns: RecentRun[];
  testTypeDistribution: Record<string, number>;
}

// Report
export interface FailedTestCaseSummary {
  testCaseId?: string;
  name: string;
  testType: string;
  httpStatus?: number;
  expectedStatus?: number;
  responseTimeMs?: number;
  errorMessage?: string;
  assertionFailure?: string;
}

export interface EndpointFailureStat {
  endpoint: string;
  method: string;
  path: string;
  totalExecutions: number;
  failedCount: number;
  failureRate: number;
  commonError?: string;
}

export interface ApiSpec {
  id: string;
  projectId: string;
  title: string;
  version?: string;
  format: string;
  operationCount: number;
  createdAt: string;
}

export interface ApiOperation {
  id: string;
  specId: string;
  method: string;
  path: string;
  operationId?: string;
  summary?: string;
  parameters?: any;
  requestSchema?: any;
  responsesSchema?: any;
  security?: any;
  createdAt: string;
}

export interface ImportSpecResponse {
  spec: ApiSpec;
  operations: ApiOperation[];
}

export interface GenerateTestsRequest {
  suiteId?: string;
  newSuiteName?: string;
  firstOrderIndex?: number;
}

export interface GenerateTestsResponse {
  suiteId?: string;
  suiteName?: string;
  generatedCount: number;
  testCases: TestCase[];
  skippedOperations: string[];
}

export interface TestRunDetailedReport {
  runId: string;
  projectId: string;
  projectName: string;
  environmentName: string;
  suiteName: string;
  status: TestRunStatus;
  startedAt?: string;
  finishedAt?: string;
  durationMs: number;
  total: number;
  passed: number;
  failed: number;
  skipped: number;
  passRate: number;
  p95ResponseTimeMs: number;
  p99ResponseTimeMs: number;
  statusDistribution: Record<string, number>;
  errorCategoryDistribution: Record<string, number>;
  endpointFailureStats: EndpointFailureStat[];
  failedTestCases: FailedTestCaseSummary[];
}

export interface ProjectReportSummary {
  projectId: string;
  projectName: string;
  totalRuns: number;
  totalTestsExecuted: number;
  totalPassed: number;
  totalFailed: number;
  overallPassRate: number;
  averageDurationMs: number;
  p95ResponseTimeMs: number;
  p99ResponseTimeMs: number;
  errorCategoryDistribution: Record<string, number>;
  endpointFailureStats: EndpointFailureStat[];
  recentRuns: TestRun[];
}

// AI Suggestions & Run Analysis
export interface AiSuggestion {
  id: string;
  projectId: string;
  operationId: string;
  operationMethod?: string;
  operationPath?: string;
  modelName: string;
  promptContext?: string;
  rationale?: string;
  suggestedCase: {
    name: string;
    testType: string;
    requestTemplate: any;
    assertionRules: any[];
    extractionRules?: any[];
  };
  status: 'PENDING' | 'APPROVED' | 'REJECTED';
  reviewedBy?: string;
  reviewedAt?: string;
  createdAt: string;
}

export interface AiFinding {
  endpoint: string;
  issueType: string;
  severity: 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL' | string;
  rootCause: string;
  recommendation: string;
}

export interface AiRunAnalysis {
  testRunId: string;
  modelUsed: string;
  overallSeverity: 'HEALTHY' | 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL' | string;
  summary: string;
  totalTests: number;
  passedTests: number;
  failedTests: number;
  findings: AiFinding[];
  analyzedAt: string;
}

export interface AiResultExplanation {
  testResultId: string;
  testRunId: string;
  testCaseName: string;
  testType: string;
  endpoint: string;
  status: string;
  severity: 'HEALTHY' | 'MEDIUM' | 'HIGH' | 'CRITICAL' | string;
  issueType: string;
  plainSummary: string;
  whatWasTested: string;
  rootCause: string;
  recommendation: string;
  assertionExplanations: string[];
  modelUsed: string;
  analyzedAt: string;
}

// Project Members
export interface ProjectMember {
  id: string;
  projectId: string;
  userId: string;
  email: string;
  fullName: string;
  role: 'OWNER' | 'ADMIN' | 'MEMBER' | 'VIEWER' | string;
  createdAt: string;
}
