import { http } from '@/utils/http';
import type {
  AuthTokenResult,
  BindContactPayload,
  ChangePasswordPayload,
  ForgetPasswordPayload,
  LoginPayload,
  MemberProfile,
  RegisterPayload,
  SendOtpPayload,
  TotpCodePayload,
  TotpSetupResp,
  UpdateAvatarPayload,
} from './types';

export const authApi = {
  /** 会员注册 */
  register(payload: RegisterPayload): Promise<AuthTokenResult> {
    return http.post<AuthTokenResult>('/h5/auth/register', payload, {
      skipAuth: true,
      noMutationReplay: true,
    });
  },

  /** 会员登录 */
  login(payload: LoginPayload): Promise<AuthTokenResult> {
    return http.post<AuthTokenResult>('/h5/auth/login', payload, {
      skipAuth: true,
      noMutationReplay: true,
    });
  },

  /** 发送匿名验证码（注册 / 找回密码） */
  sendAuthOtp(payload: SendOtpPayload): Promise<void> {
    return http.post<void>('/h5/auth/send-otp', payload, {
      skipAuth: true,
      noMutationReplay: true,
    });
  },

  /** 忘记密码自助重置 */
  forgetPassword(payload: ForgetPasswordPayload): Promise<void> {
    return http.post<void>('/h5/auth/forget-password', payload, {
      skipAuth: true,
      noMutationReplay: true,
    });
  },

  /** 发送会员验证码（绑定手机/邮箱、绑卡等） */
  sendMemberOtp(payload: SendOtpPayload): Promise<void> {
    return http.post<void>('/h5/member/send-otp', payload, {
      noMutationReplay: true,
    });
  },

  /** 获取当前登录会员档案 */
  getProfile(): Promise<MemberProfile> {
    return http.get<MemberProfile>('/h5/member/profile');
  },

  /** 修改会员头像 */
  updateAvatar(payload: UpdateAvatarPayload): Promise<MemberProfile | void> {
    return http.post<MemberProfile | void>('/h5/member/avatar', payload, {
      noMutationReplay: true,
    });
  },

  /** 绑定手机或邮箱 */
  bindContact(payload: BindContactPayload): Promise<MemberProfile | void> {
    return http.post<MemberProfile | void>('/h5/member/bind-contact', payload, {
      noMutationReplay: true,
    });
  },

  /** 修改登录密码 */
  changePassword(payload: ChangePasswordPayload): Promise<void> {
    return http.post<void>('/h5/member/change-password', payload, {
      noMutationReplay: true,
    });
  },

  /** 生成 Google 2FA 密钥 */
  setupTotp(): Promise<TotpSetupResp> {
    return http.post<TotpSetupResp>('/h5/member/totp/setup', {}, {
      noMutationReplay: true,
    });
  },

  /** 校验并启用 Google 2FA */
  enableTotp(payload: TotpCodePayload): Promise<void> {
    return http.post<void>('/h5/member/totp/enable', payload, {
      noMutationReplay: true,
    });
  },

  /** 校验并关闭 Google 2FA */
  disableTotp(payload: TotpCodePayload): Promise<void> {
    return http.post<void>('/h5/member/totp/disable', payload, {
      noMutationReplay: true,
    });
  },
};
