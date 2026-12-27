import React, { useEffect, useState } from 'react';
import { ShieldCheck, KeyRound, User as UserIcon, Save, CheckCircle2 } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { authApi } from '../api/authApi';

export const AccountPage: React.FC = () => {
  const { user, refreshUser } = useAuth();
  const { showToast } = useToast();

  const [fullName, setFullName] = useState(user?.fullName || '');
  const [savingProfile, setSavingProfile] = useState(false);

  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [changingPass, setChangingPass] = useState(false);

  useEffect(() => {
    if (user?.fullName) {
      setFullName(user.fullName);
    }
  }, [user?.fullName]);

  const handleSaveProfile = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!fullName.trim()) {
      showToast('Vui lòng nhập họ và tên', 'error');
      return;
    }
    setSavingProfile(true);
    try {
      await authApi.updateProfile(fullName.trim());
      await refreshUser();
      showToast('Đã cập nhật thông tin tài khoản', 'success');
    } catch (err: any) {
      showToast(err?.response?.data?.message || 'Không cập nhật được thông tin', 'error');
    } finally {
      setSavingProfile(false);
    }
  };

  const handleChangePassword = async (e: React.FormEvent) => {
    e.preventDefault();
    if (newPassword.length < 6) {
      showToast('Mật khẩu mới cần tối thiểu 6 ký tự', 'error');
      return;
    }
    if (newPassword !== confirmPassword) {
      showToast('Mật khẩu xác nhận không khớp', 'error');
      return;
    }
    setChangingPass(true);
    try {
      await authApi.changePassword(currentPassword, newPassword);
      setCurrentPassword('');
      setNewPassword('');
      setConfirmPassword('');
      showToast('Đã đổi mật khẩu thành công', 'success');
    } catch (err: any) {
      showToast(err?.response?.data?.message || 'Không đổi được mật khẩu', 'error');
    } finally {
      setChangingPass(false);
    }
  };

  const status = (user?.status || 'ACTIVE').toUpperCase();
  const statusColor =
    status === 'ACTIVE'
      ? { bg: 'rgba(16, 185, 129, 0.15)', text: '#34d399' }
      : status === 'LOCKED'
      ? { bg: 'rgba(245, 158, 11, 0.15)', text: '#fbbf24' }
      : { bg: 'rgba(239, 68, 68, 0.15)', text: '#f87171' };

  return (
    <div style={{ maxWidth: '880px', margin: '0 auto', padding: '32px 24px', display: 'flex', flexDirection: 'column', gap: '24px' }}>
      <div>
        <h1 style={{ fontSize: '24px', fontWeight: 700, marginBottom: '6px' }}>Tài khoản &amp; Bảo mật</h1>
        <p style={{ color: 'var(--text-muted)', fontSize: '14px' }}>
          Quản lý thông tin cá nhân, vai trò hệ thống và đổi mật khẩu đăng nhập.
        </p>
      </div>

      {/* Account Overview Card */}
      <div className="card" style={{ display: 'flex', flexWrap: 'wrap', justifyContent: 'space-between', alignItems: 'center', gap: '16px' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: '14px' }}>
          <div
            style={{
              width: '48px',
              height: '48px',
              borderRadius: '50%',
              backgroundColor: 'var(--primary-light)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            <UserIcon size={24} color="var(--primary)" />
          </div>
          <div>
            <div style={{ fontSize: '16px', fontWeight: 600 }}>{user?.fullName}</div>
            <div style={{ fontSize: '13px', color: 'var(--text-muted)' }}>{user?.email}</div>
          </div>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: '10px', flexWrap: 'wrap' }}>
          <span
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '6px',
              padding: '4px 10px',
              borderRadius: '999px',
              fontSize: '12px',
              fontWeight: 600,
              backgroundColor: user?.role === 'ADMIN' ? 'rgba(99, 102, 241, 0.18)' : 'rgba(148, 163, 184, 0.15)',
              color: user?.role === 'ADMIN' ? '#818cf8' : 'var(--text-muted)',
            }}
          >
            <ShieldCheck size={14} />
            Vai trò: {user?.role || 'USER'}
          </span>

          <span
            style={{
              display: 'inline-flex',
              alignItems: 'center',
              gap: '6px',
              padding: '4px 10px',
              borderRadius: '999px',
              fontSize: '12px',
              fontWeight: 600,
              backgroundColor: statusColor.bg,
              color: statusColor.text,
            }}
          >
            <CheckCircle2 size={14} />
            Trạng thái: {status}
          </span>
        </div>
      </div>

      {/* Update Profile Card */}
      <div className="card">
        <h2 style={{ fontSize: '16px', fontWeight: 600, marginBottom: '16px', display: 'flex', alignItems: 'center', gap: '8px' }}>
          <UserIcon size={18} color="var(--primary)" />
          Thông tin cá nhân
        </h2>
        <form onSubmit={handleSaveProfile} style={{ display: 'flex', flexDirection: 'column', gap: '14px', maxWidth: '480px' }}>
          <div>
            <label style={{ display: 'block', fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Email</label>
            <input type="email" value={user?.email || ''} disabled style={{ opacity: 0.7 }} />
          </div>
          <div>
            <label style={{ display: 'block', fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Họ và tên</label>
            <input
              type="text"
              value={fullName}
              onChange={(e) => setFullName(e.target.value)}
              placeholder="Nhập họ tên của bạn"
              required
            />
          </div>
          <div>
            <button
              type="submit"
              disabled={savingProfile}
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: '8px',
                padding: '9px 18px',
                backgroundColor: 'var(--primary)',
                color: '#fff',
                borderRadius: 'var(--radius)',
                fontWeight: 600,
                fontSize: '13px',
              }}
            >
              <Save size={15} />
              {savingProfile ? 'Đang lưu...' : 'Lưu thay đổi'}
            </button>
          </div>
        </form>
      </div>

      {/* Change Password Card */}
      <div className="card">
        <h2 style={{ fontSize: '16px', fontWeight: 600, marginBottom: '16px', display: 'flex', alignItems: 'center', gap: '8px' }}>
          <KeyRound size={18} color="var(--primary)" />
          Đổi mật khẩu
        </h2>
        <form onSubmit={handleChangePassword} style={{ display: 'flex', flexDirection: 'column', gap: '14px', maxWidth: '480px' }}>
          <div>
            <label style={{ display: 'block', fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Mật khẩu hiện tại</label>
            <input
              type="password"
              value={currentPassword}
              onChange={(e) => setCurrentPassword(e.target.value)}
              required
            />
          </div>
          <div>
            <label style={{ display: 'block', fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Mật khẩu mới (tối thiểu 6 ký tự)</label>
            <input
              type="password"
              value={newPassword}
              onChange={(e) => setNewPassword(e.target.value)}
              required
              minLength={6}
            />
          </div>
          <div>
            <label style={{ display: 'block', fontSize: '13px', color: 'var(--text-muted)', marginBottom: '6px' }}>Nhập lại mật khẩu mới</label>
            <input
              type="password"
              value={confirmPassword}
              onChange={(e) => setConfirmPassword(e.target.value)}
              required
              minLength={6}
            />
          </div>
          <div>
            <button
              type="submit"
              disabled={changingPass}
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: '8px',
                padding: '9px 18px',
                backgroundColor: 'var(--primary)',
                color: '#fff',
                borderRadius: 'var(--radius)',
                fontWeight: 600,
                fontSize: '13px',
              }}
            >
              <KeyRound size={15} />
              {changingPass ? 'Đang cập nhật...' : 'Cập nhật mật khẩu'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
