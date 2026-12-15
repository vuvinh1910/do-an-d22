import api from './client';
import {
  ApiOperation,
  ApiResponse,
  ApiSpec,
  GenerateTestsRequest,
  GenerateTestsResponse,
  ImportSpecResponse,
  TestCase,
} from '../types';

export const explorerApi = {
  getSpecsByProject: async (projectId: string): Promise<ApiSpec[]> => {
    const res = await api.get<ApiResponse<ApiSpec[]>>(`/projects/${projectId}/specs`);
    return res.data.data;
  },

  getOperationsByProject: async (projectId: string): Promise<ApiOperation[]> => {
    const res = await api.get<ApiResponse<ApiOperation[]>>(`/projects/${projectId}/operations`);
    return res.data.data;
  },

  getOperationsBySpec: async (specId: string): Promise<ApiOperation[]> => {
    const res = await api.get<ApiResponse<ApiOperation[]>>(`/specs/${specId}/operations`);
    return res.data.data;
  },

  importSpec: async (projectId: string, filename: string, content: string): Promise<ImportSpecResponse> => {
    const res = await api.post<ApiResponse<ImportSpecResponse>>(`/projects/${projectId}/specs/import`, {
      filename,
      content,
    });
    return res.data.data;
  },

  importSpecFile: async (projectId: string, file: File): Promise<ImportSpecResponse> => {
    const formData = new FormData();
    formData.append('file', file);
    const res = await api.post<ApiResponse<ImportSpecResponse>>(
      `/projects/${projectId}/specs/import-file`,
      formData,
      { headers: { 'Content-Type': 'multipart/form-data' } }
    );
    return res.data.data;
  },

  importSpecFromUrl: async (projectId: string, url: string): Promise<ImportSpecResponse> => {
    const res = await api.post<ApiResponse<ImportSpecResponse>>(`/projects/${projectId}/specs/import-url`, {
      url,
    });
    return res.data.data;
  },

  deleteSpec: async (specId: string): Promise<void> => {
    await api.delete(`/specs/${specId}`);
  },

  generateTestsForOperation: async (
    operationId: string,
    payload: GenerateTestsRequest
  ): Promise<GenerateTestsResponse> => {
    const res = await api.post<ApiResponse<GenerateTestsResponse>>(
      `/operations/${operationId}/generate-tests`,
      payload
    );
    return res.data.data;
  },

  generateTestsForSpec: async (
    specId: string,
    payload: GenerateTestsRequest
  ): Promise<GenerateTestsResponse> => {
    const res = await api.post<ApiResponse<GenerateTestsResponse>>(
      `/specs/${specId}/generate-tests`,
      payload
    );
    return res.data.data;
  },

  configureChain: async (payload: {
    suiteId?: string;
    firstOrderIndex?: number;
    steps: {
      testCaseId: string;
      extractions?: { variableName: string; source: 'BODY' | 'HEADER'; jsonPath?: string; headerName?: string }[];
      bindings?: Record<string, string>;
    }[];
  }): Promise<TestCase[]> => {
    const res = await api.post<ApiResponse<TestCase[]>>('/test-cases/chain', payload);
    return res.data.data;
  },
};
