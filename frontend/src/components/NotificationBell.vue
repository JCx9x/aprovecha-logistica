<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import AppIcon from './AppIcon.vue'
import {
  getNotificationSettings,
  getUnreadCount,
  listNotifications,
  markAllNotificationsRead,
  markNotificationRead,
  saveNotificationSettings,
  type AppNotification,
  type NotificationSettings,
} from '../api/notifications'
import { formatDateTime } from '../utils/trip'

/*
 * Campana de avisos (E10-2) en la cabecera: número de no leídos (se consulta cada minuto), lista
 * de los últimos avisos y preferencias de email y push del usuario.
 */
const POLL_MS = 60000

const router = useRouter()
const open = ref(false)
const unread = ref(0)
const items = ref<AppNotification[]>([])
const settings = ref<NotificationSettings | null>(null)
const error = ref('')
let timer: ReturnType<typeof setInterval> | undefined

async function refreshCount() {
  try {
    unread.value = await getUnreadCount()
  } catch {
    // sin API (o sin sesión) la campana se queda a cero
  }
}

onMounted(() => {
  void refreshCount()
  timer = setInterval(refreshCount, POLL_MS)
})
onBeforeUnmount(() => clearInterval(timer))

async function toggle() {
  open.value = !open.value
  if (!open.value) return
  error.value = ''
  try {
    ;[items.value, settings.value] = await Promise.all([
      listNotifications(),
      getNotificationSettings(),
    ])
    unread.value = items.value.filter((n) => !n.readAt).length
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  }
}

async function go(n: AppNotification) {
  open.value = false
  if (!n.readAt) {
    n.readAt = new Date().toISOString()
    unread.value = Math.max(0, unread.value - 1)
    void markNotificationRead(n.id).catch(() => {})
  }
  await router.push(n.link)
}

async function readAll() {
  await markAllNotificationsRead()
  const now = new Date().toISOString()
  items.value = items.value.map((n) => ({ ...n, readAt: n.readAt ?? now }))
  unread.value = 0
}

async function save(change: Partial<NotificationSettings>) {
  if (!settings.value) return
  try {
    settings.value = await saveNotificationSettings({ ...settings.value, ...change })
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  }
}
</script>

<template>
  <div class="bell">
    <button
      type="button"
      class="bell-button"
      :aria-label="unread ? `Avisos: ${unread} sin leer` : 'Avisos'"
      :aria-expanded="open"
      @click="toggle"
    >
      <AppIcon name="bell" :size="20" />
      <span v-if="unread" class="count">{{ unread > 99 ? '99+' : unread }}</span>
    </button>
    <div v-if="open" class="dropdown card" role="dialog" aria-label="Avisos">
      <header class="row">
        <h2>Avisos</h2>
        <button v-if="unread" type="button" class="link small" @click="readAll">
          Marcar todo como leído
        </button>
      </header>
      <p v-if="error" class="small error" role="alert">{{ error }}</p>
      <p v-else-if="!items.length" class="small muted">No tienes avisos.</p>
      <ul class="items">
        <li v-for="n in items" :key="n.id">
          <button type="button" :class="{ unread: !n.readAt }" @click="go(n)">
            <span class="strong">{{ n.title }}</span>
            <span class="small">{{ n.body }}</span>
            <span class="small muted">{{ formatDateTime(n.createdAt) }}</span>
          </button>
        </li>
      </ul>
      <fieldset v-if="settings" class="prefs">
        <legend class="small strong">Recibir avisos</legend>
        <label class="small">
          <input
            type="checkbox"
            :checked="settings.emailEnabled"
            @change="save({ emailEnabled: ($event.target as HTMLInputElement).checked })"
          />
          Por email
        </label>
        <label class="small">
          <input
            type="checkbox"
            :checked="settings.pushEnabled"
            @change="save({ pushEnabled: ($event.target as HTMLInputElement).checked })"
          />
          En el móvil (app de JunCan)
        </label>
      </fieldset>
    </div>
  </div>
</template>

<style scoped>
.bell {
  position: relative;
}
.bell-button {
  position: relative;
  display: inline-grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border: 0;
  border-radius: 50%;
  background: transparent;
  color: #fff;
  cursor: pointer;
}
.bell-button:hover {
  background: rgb(255 255 255 / 0.08);
}
.count {
  position: absolute;
  top: 2px;
  right: 0;
  min-width: 18px;
  padding: 0 4px;
  border-radius: 9px;
  background: var(--color-error);
  color: #fff;
  font-size: 11px;
  font-weight: 700;
  line-height: 18px;
}
.dropdown {
  position: absolute;
  right: 0;
  top: 48px;
  z-index: 20;
  width: min(360px, calc(100vw - 32px));
  max-height: 70vh;
  overflow-y: auto;
  color: var(--color-text);
  text-align: left;
}
.row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}
.row h2 {
  margin: 0;
  font-size: 16px;
}
.link {
  border: 0;
  background: none;
  color: var(--color-primary);
  text-decoration: underline;
  cursor: pointer;
}
.items {
  display: grid;
  gap: 4px;
  list-style: none;
  margin: 8px 0;
  padding: 0;
}
.items button {
  display: grid;
  gap: 2px;
  width: 100%;
  padding: 8px 10px;
  border: 0;
  border-radius: var(--radius);
  background: none;
  color: inherit;
  font: inherit;
  text-align: left;
  cursor: pointer;
}
.items button:hover {
  background: var(--color-surface-alt);
}
.items button.unread {
  border-left: 3px solid var(--color-primary);
  background: var(--color-surface-alt);
}
.prefs {
  display: grid;
  gap: 6px;
  margin: 0;
  padding: 10px 0 0;
  border: 0;
  border-top: 1px solid var(--color-border);
}
.prefs label {
  display: flex;
  align-items: center;
  gap: 8px;
}
</style>
