import api from './client';
import { ApiResponse, ProjectReportSummary, TestRunDetailedReport } from '../types';

export const reportApi = {
  getProjectReport: async (projectId: string): Promise<ProjectReportSummary> => {
    const res = await api.get<ApiResponse<ProjectReportSummary>>(`/projects/${projectId}/reports`);
    return res.data.data;
  },

  getTestRunReport: async (runId: string): Promise<TestRunDetailedReport> => {
    const res = await api.get<ApiResponse<TestRunDetailedReport>>(`/test-runs/${runId}/report`);
    return res.data.data;
  },
};
