import api from './client';
import { ApiResponse, Environment, EnvironmentVariable } from '../types';

export const environmentApi = {
  getEnvironments: async (projectId: string): Promise<Environment[]> => {
    const res = await api.get<ApiResponse<Environment[]>>(`/projects/${projectId}/environments`);
    return res.data.data;
  },

  getEnvironmentById: async (id: string): Promise<Environment> => {
    const res = await api.get<ApiResponse<Environment>>(`/environments/${id}`);
    return res.data.data;
  },

  createEnvironment: async (
    projectId: string,
    data: { name: string; baseUrl: string; isDefault?: boolean; isActive?: boolean }
  ): Promise<Environment> => {
    const res = await api.post<ApiResponse<Environment>>(`/projects/${projectId}/environments`, data);
    return res.data.data;
  },

  updateEnvironment: async (
    id: string,
    data: { name: string; baseUrl: string; isDefault?: boolean; isActive?: boolean }
  ): Promise<Environment> => {
    const res = await api.put<ApiResponse<Environment>>(`/environments/${id}`, data);
    return res.data.data;
  },

  deleteEnvironment: async (id: string): Promise<void> => {
    await api.delete(`/environments/${id}`);
  },

  // Variables
  getVariables: async (environmentId: string, reveal = false): Promise<EnvironmentVariable[]> => {
    const res = await api.get<ApiResponse<EnvironmentVariable[]>>(`/environments/${environmentId}/variables?reveal=${reveal}`);
    return res.data.data;
  },

  createVariable: async (
    environmentId: string,
    data: { key: string; value: string; isSecret?: boolean }
  ): Promise<EnvironmentVariable> => {
    const res = await api.post<ApiResponse<EnvironmentVariable>>(`/environments/${environmentId}/variables`, data);
    return res.data.data;
  },

  updateVariable: async (
    id: string,
    data: { key: string; value: string; isSecret?: boolean }
  ): Promise<EnvironmentVariable> => {
    const res = await api.put<ApiResponse<EnvironmentVariable>>(`/variables/${id}`, data);
    return res.data.data;
  },

  deleteVariable: async (id: string): Promise<void> => {
    await api.delete(`/variables/${id}`);
  },
};
