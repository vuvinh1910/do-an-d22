import api from './client';
import { ApiResponse, Project } from '../types';

export const projectApi = {
  getProjects: async (): Promise<Project[]> => {
    const res = await api.get<ApiResponse<Project[]>>('/projects');
    return res.data.data;
  },

  getProjectById: async (id: string): Promise<Project> => {
    const res = await api.get<ApiResponse<Project>>(`/projects/${id}`);
    return res.data.data;
  },

  createProject: async (data: { name: string; description?: string }): Promise<Project> => {
    const res = await api.post<ApiResponse<Project>>('/projects', data);
    return res.data.data;
  },

  updateProject: async (id: string, data: { name: string; description?: string }): Promise<Project> => {
    const res = await api.put<ApiResponse<Project>>(`/projects/${id}`, data);
    return res.data.data;
  },

  deleteProject: async (id: string): Promise<void> => {
    await api.delete(`/projects/${id}`);
  },
};
