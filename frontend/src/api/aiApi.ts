import api from './client';
import { AiResultExplanation, AiRunAnalysis, AiSuggestion, ApiResponse, TestCase } from '../types';

export const aiApi = {
  generateSuggestions: async (
    operationId: string,
    payload?: { promptContext?: string; maxSuggestions?: number }
  ): Promise<AiSuggestion[]> => {
    const res = await api.post<ApiResponse<AiSuggestion[]>>(
      `/operations/${operationId}/ai-suggestions/generate`,
      payload || {}
    );
    return res.data.data;
  },

  getSuggestionsByProject: async (projectId: string, status?: string): Promise<AiSuggestion[]> => {
    const query = status && status !== 'ALL' ? `?status=${encodeURIComponent(status)}` : '';
    const res = await api.get<ApiResponse<AiSuggestion[]>>(`/projects/${projectId}/ai-suggestions${query}`);
    return res.data.data;
  },

  approveSuggestion: async (suggestionId: string, suiteId?: string): Promise<TestCase> => {
    const res = await api.post<ApiResponse<TestCase>>(
      `/ai-suggestions/${suggestionId}/approve`,
      suiteId ? { suiteId } : {}
    );
    return res.data.data;
  },

  rejectSuggestion: async (suggestionId: string): Promise<AiSuggestion> => {
    const res = await api.post<ApiResponse<AiSuggestion>>(`/ai-suggestions/${suggestionId}/reject`);
    return res.data.data;
  },

  deleteSuggestion: async (suggestionId: string): Promise<void> => {
    await api.delete(`/ai-suggestions/${suggestionId}`);
  },

  analyzeTestRun: async (runId: string): Promise<AiRunAnalysis> => {
    const res = await api.post<ApiResponse<AiRunAnalysis>>(`/test-runs/${runId}/ai-analysis`);
    return res.data.data;
  },

  explainTestResult: async (resultId: string): Promise<AiResultExplanation> => {
    const res = await api.post<ApiResponse<AiResultExplanation>>(`/test-results/${resultId}/ai-explain`);
    return res.data.data;
  },
};
