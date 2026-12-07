import api from './client';
import { ApiResponse, DashboardMetrics } from '../types';

export const dashboardApi = {
  getDashboardMetrics: async (projectId: string): Promise<DashboardMetrics> => {
    const res = await api.get<ApiResponse<DashboardMetrics>>(`/projects/${projectId}/dashboard`);
    return res.data.data;
  },
};
