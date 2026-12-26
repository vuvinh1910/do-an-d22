import api from './client';
import { ApiResponse, TestRun, TestRunCreateRequest, TestRunResultsResponse } from '../types';

export const testrunApi = {
  createTestRun: async (data: TestRunCreateRequest): Promise<TestRun> => {
    const res = await api.post<ApiResponse<TestRun>>('/test-runs', data);
    return res.data.data;
  },

  getTestRuns: async (projectId: string): Promise<TestRun[]> => {
    const res = await api.get<ApiResponse<TestRun[]>>(`/test-runs?projectId=${projectId}`);
    return res.data.data;
  },

  getTestRunById: async (id: string): Promise<TestRun> => {
    const res = await api.get<ApiResponse<TestRun>>(`/test-runs/${id}`);
    return res.data.data;
  },

  getTestRunResults: async (id: string): Promise<TestRunResultsResponse> => {
    const res = await api.get<ApiResponse<TestRunResultsResponse>>(`/test-runs/${id}/results`);
    return res.data.data;
  },

  cancelTestRun: async (id: string): Promise<TestRun> => {
    const res = await api.post<ApiResponse<TestRun>>(`/test-runs/${id}/cancel`);
    return res.data.data;
  },

  rerunTestRun: async (id: string): Promise<TestRun> => {
    const res = await api.post<ApiResponse<TestRun>>(`/test-runs/${id}/rerun`);
    return res.data.data;
  },

  deleteTestRun: async (id: string): Promise<void> => {
    await api.delete(`/test-runs/${id}`);
  },
};
