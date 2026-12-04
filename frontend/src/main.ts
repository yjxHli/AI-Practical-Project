import { createPinia } from 'pinia'
import { createApp } from 'vue'
import App from './App.vue'
import { setUnauthorizedHandler } from './api/http'
import router from './router'
import { handleUnauthorized } from './stores/auth'
import './styles/index.css'

const app = createApp(App)

app.use(createPinia())
app.use(router)

// 401 统一拦截：清会话并跳登录页（保留 redirect）；公开路由不重复跳转。
setUnauthorizedHandler(() => {
  void handleUnauthorized(router)
})

app.mount('#app')
