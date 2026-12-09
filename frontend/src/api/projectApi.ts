import api from './client';
import { ApiResponse, Project, ProjectMember } from '../types';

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

  getMembers: async (projectId: string): Promise<ProjectMember[]> => {
    const res = await api.get<ApiResponse<ProjectMember[]>>(`/projects/${projectId}/members`);
    return res.data.data;
  },

  addMember: async (projectId: string, data: { email: string; role: string }): Promise<ProjectMember> => {
    const res = await api.post<ApiResponse<ProjectMember>>(`/projects/${projectId}/members`, data);
    return res.data.data;
  },

  updateMemberRole: async (projectId: string, memberUserId: string, role: string): Promise<ProjectMember> => {
    const res = await api.put<ApiResponse<ProjectMember>>(`/projects/${projectId}/members/${memberUserId}`, {
      role,
    });
    return res.data.data;
  },

  removeMember: async (projectId: string, memberUserId: string): Promise<void> => {
    await api.delete(`/projects/${projectId}/members/${memberUserId}`);
  },
};
