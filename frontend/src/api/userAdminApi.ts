import api from './client';
import { ApiResponse, User } from '../types';

export const userAdminApi = {
  listUsers: async (): Promise<User[]> => {
    const res = await api.get<ApiResponse<User[]>>('/admin/users');
    return res.data.data;
  },

  updateStatus: async (userId: string, status: 'ACTIVE' | 'LOCKED' | 'DISABLED'): Promise<User> => {
    const res = await api.patch<ApiResponse<User>>(`/admin/users/${userId}/status`, { status });
    return res.data.data;
  },

  updateRole: async (userId: string, role: 'ADMIN' | 'USER'): Promise<User> => {
    const res = await api.patch<ApiResponse<User>>(`/admin/users/${userId}/role`, { role });
    return res.data.data;
  },
};
