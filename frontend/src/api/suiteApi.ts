import api from './client';
import { ApiResponse, TestCase, TestSuite } from '../types';

export const suiteApi = {
  getSuites: async (projectId: string): Promise<TestSuite[]> => {
    const res = await api.get<ApiResponse<TestSuite[]>>(`/projects/${projectId}/suites`);
    return res.data.data;
  },

  getSuiteById: async (id: string): Promise<TestSuite> => {
    const res = await api.get<ApiResponse<TestSuite>>(`/suites/${id}`);
    return res.data.data;
  },

  createSuite: async (projectId: string, data: { name: string; description?: string }): Promise<TestSuite> => {
    const res = await api.post<ApiResponse<TestSuite>>(`/projects/${projectId}/suites`, data);
    return res.data.data;
  },

  updateSuite: async (id: string, data: { name: string; description?: string }): Promise<TestSuite> => {
    const res = await api.put<ApiResponse<TestSuite>>(`/suites/${id}`, data);
    return res.data.data;
  },

  deleteSuite: async (id: string): Promise<void> => {
    await api.delete(`/suites/${id}`);
  },

  addTestCaseToSuite: async (suiteId: string, testCaseId: string, orderIndex?: number): Promise<void> => {
    await api.post(`/suites/${suiteId}/test-cases`, { testCaseId, orderIndex });
  },

  removeTestCaseFromSuite: async (suiteId: string, testCaseId: string): Promise<void> => {
    await api.delete(`/suites/${suiteId}/test-cases/${testCaseId}`);
  },

  getTestCasesInSuite: async (suiteId: string): Promise<TestCase[]> => {
    const res = await api.get<ApiResponse<TestCase[]>>(`/suites/${suiteId}/test-cases`);
    return res.data.data;
  },
};
