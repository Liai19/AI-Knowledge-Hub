import { defineStore } from 'pinia'
import { getMe, loginApi, logoutApi, registerApi } from '@/api/auth'

const TOKEN_KEY = 'akh_token'
const USER_KEY = 'akh_user'

function readStoredUser() {
  try {
    return JSON.parse(localStorage.getItem(USER_KEY)) || null
  } catch {
    return null
  }
}

export const useUserStore = defineStore('user', {
  state: () => ({
    token: localStorage.getItem(TOKEN_KEY) || '',
    user: readStoredUser(),
  }),

  getters: {
    isLoggedIn: (state) => !!state.token,
    role: (state) => state.user?.role || 'USER',
  },

  actions: {
    setAuth(token, user) {
      this.token = token
      this.user = user
      localStorage.setItem(TOKEN_KEY, token)
      localStorage.setItem(USER_KEY, JSON.stringify(user))
    },

    clearAuth() {
      this.token = ''
      this.user = null
      localStorage.removeItem(TOKEN_KEY)
      localStorage.removeItem(USER_KEY)
    },

    async login(form) {
      const data = await loginApi(form)
      this.setAuth(data.token, data.user)
      return data
    },

    async register(form) {
      const data = await registerApi(form)
      this.setAuth(data.token, data.user)
      return data
    },

    async fetchMe() {
      const user = await getMe()
      this.user = user
      localStorage.setItem(USER_KEY, JSON.stringify(user))
      return user
    },

    async logout() {
      try {
        await logoutApi()
      } finally {
        this.clearAuth()
      }
    },
  },
})
