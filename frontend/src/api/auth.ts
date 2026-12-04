import { request } from './http'

/**
 * 认证 API（登录/退出/当前用户）。
 * Implements: plan.md#3.2 user-service 接口表（/api/v1/auth/login|logout|me）；spec.md#REQ-01、REQ-63。
 */

export interface UserView {
  role: string
  permissions: string[]
  dataScope: string
  city: string
}

export interface LoginCommand {
  account: string
  password: string
  rememberMe: boolean
}

export interface LoginResult {
  token: string
  user: UserView
}

export interface MeResult {
  user: UserView
  permissionPoints: string[]
}

export function login(command: LoginCommand): Promise<LoginResult> {
  return request<LoginResult>({ url: '/auth/login', method: 'post', data: command })
}

export function logout(): Promise<void> {
  return request<void>({ url: '/auth/logout', method: 'post' })
}

export function me(): Promise<MeResult> {
  return request<MeResult>({ url: '/auth/me', method: 'get' })
}
