import api from './client';
import { ApiOperation, ApiResponse, ApiSpec } from '../types';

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
};
