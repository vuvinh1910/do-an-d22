import api from './client';
import { ApiResponse, TestCase } from '../types';

export const testcaseApi = {
  getTestCases: async (projectId: string): Promise<TestCase[]> => {
    const res = await api.get<ApiResponse<TestCase[]>>(`/projects/${projectId}/test-cases`);
    return res.data.data;
  },

  getTestCaseById: async (id: string): Promise<TestCase> => {
    const res = await api.get<ApiResponse<TestCase>>(`/test-cases/${id}`);
    return res.data.data;
  },

  createTestCase: async (projectId: string, data: any): Promise<TestCase> => {
    const res = await api.post<ApiResponse<TestCase>>(`/projects/${projectId}/test-cases`, data);
    return res.data.data;
  },

  updateTestCase: async (id: string, data: any): Promise<TestCase> => {
    const res = await api.put<ApiResponse<TestCase>>(`/test-cases/${id}`, data);
    return res.data.data;
  },

  deleteTestCase: async (id: string): Promise<void> => {
    await api.delete(`/test-cases/${id}`);
  },
};
