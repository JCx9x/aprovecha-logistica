<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import AppIcon from './AppIcon.vue'
import {
  getConversation,
  listMessagesAfter,
  markConversationRead,
  sendMessage,
  subscribeToMatch,
  type ChatMessage,
  type Conversation,
} from '../api/chat'
import { formatDateTime } from '../utils/trip'

/*
 * Chat con la otra parte de una coincidencia (E10-1). Lee la conversación de la API, recibe los
 * mensajes nuevos por WebSocket y, si no hay conexión, consulta la API cada 15 s. El teléfono de
 * la otra parte solo aparece cuando hay reserva.
 */
const props = defineProps<{ orgId: string; matchId: string; title: string }>()

const POLL_MS = 15000

const conversation = ref<Conversation | null>(null)
const messages = ref<ChatMessage[]>([])
const draft = ref('')
const sending = ref(false)
const error = ref('')
const connected = ref(false)
const list = ref<HTMLOListElement | null>(null)
let unsubscribe: () => void = () => {}
let timer: ReturnType<typeof setInterval> | undefined

const lastId = computed(() => messages.value[messages.value.length - 1]?.id ?? 0)
const contactsText = computed(() => {
  const c = conversation.value
  if (!c) return ''
  if (!c.bookingId) return 'Teléfono visible tras la reserva'
  if (!c.contacts.length) return 'Sin teléfono de contacto'
  return c.contacts.map((p) => `${p.fullName} · ${p.phone}`).join(' · ')
})

function add(incoming: ChatMessage[], markRead = true) {
  const known = new Set(messages.value.map((m) => m.id))
  const fresh = incoming.filter((m) => !known.has(m.id))
  if (!fresh.length) return
  messages.value = [...messages.value, ...fresh].sort((a, b) => a.id - b.id)
  if (markRead && fresh.some((m) => m.senderOrgId !== props.orgId)) {
    void markConversationRead(props.orgId, props.matchId).catch(() => {})
  }
  void nextTick(() => {
    if (list.value) list.value.scrollTop = list.value.scrollHeight
  })
}

async function poll() {
  if (connected.value) return
  try {
    add(await listMessagesAfter(props.orgId, props.matchId, lastId.value))
  } catch {
    // se reintenta en la siguiente vuelta
  }
}

async function load() {
  unsubscribe()
  clearInterval(timer)
  error.value = ''
  messages.value = []
  try {
    conversation.value = await getConversation(props.orgId, props.matchId)
    add(conversation.value.messages, false)
    if (conversation.value.unread) {
      void markConversationRead(props.orgId, props.matchId).catch(() => {})
    }
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
    return
  }
  unsubscribe = subscribeToMatch(
    props.matchId,
    (m) => add([m]),
    (state) => {
      const reconnected = state && !connected.value
      connected.value = state
      // Al reconectar se recuperan los que llegaron sin conexión
      if (reconnected) {
        void listMessagesAfter(props.orgId, props.matchId, lastId.value)
          .then((list) => add(list))
          .catch(() => {})
      }
    },
  )
  timer = setInterval(poll, POLL_MS)
}
watch(() => [props.orgId, props.matchId], load, { immediate: true })
onBeforeUnmount(() => {
  unsubscribe()
  clearInterval(timer)
})

async function send() {
  const body = draft.value.trim()
  if (!body || sending.value) return
  sending.value = true
  error.value = ''
  try {
    add([await sendMessage(props.orgId, props.matchId, body)])
    draft.value = ''
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    sending.value = false
  }
}
</script>

<template>
  <section class="chat card" aria-label="Chat con la otra parte">
    <header class="chat-head">
      <span class="avatar" aria-hidden="true"><AppIcon name="user" /></span>
      <div>
        <p class="strong">{{ conversation?.counterpart.legalName ?? title }}</p>
        <p class="small light">
          <AppIcon v-if="conversation?.contacts.length" name="phone" :size="12" />
          {{ contactsText }}
        </p>
      </div>
    </header>
    <ol ref="list" class="messages" aria-live="polite">
      <li v-if="!messages.length" class="small muted">
        Escribe a la otra parte para acordar los detalles de la carga: muelle, horario, trampilla…
      </li>
      <li v-for="m in messages" :key="m.id" :class="{ mine: m.senderOrgId === orgId }">
        <span class="bubble">{{ m.body }}</span>
        <span class="small muted">
          {{ m.senderOrgId === orgId ? 'Tú' : m.senderName }} · {{ formatDateTime(m.createdAt) }}
          <template v-if="m.senderOrgId === orgId && m.readAt"> · Leído</template>
        </span>
      </li>
    </ol>
    <p v-if="error" class="small error chat-error" role="alert">{{ error }}</p>
    <form class="composer" @submit.prevent="send">
      <label class="visually-hidden" for="chat-input">Mensaje</label>
      <input
        id="chat-input"
        v-model="draft"
        placeholder="Escribe un mensaje"
        maxlength="2000"
        autocomplete="off"
      />
      <button
        type="submit"
        class="btn btn-dark"
        aria-label="Enviar mensaje"
        :disabled="sending || !draft.trim()"
      >
        <AppIcon name="send" :size="16" />
      </button>
    </form>
  </section>
</template>

<style scoped>
.chat {
  display: grid;
  grid-template-rows: auto 1fr auto auto;
  padding: 0;
  overflow: hidden;
}
.chat-head {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 16px;
  background: var(--color-primary);
  color: #fff;
}
.light {
  color: #a9c6d8;
}
.avatar {
  display: inline-grid;
  place-items: center;
  flex-shrink: 0;
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: var(--color-primary-light);
}
.messages {
  display: grid;
  align-content: start;
  gap: 12px;
  list-style: none;
  margin: 0;
  padding: 16px;
  min-height: 160px;
  overflow-y: auto;
}
.messages li {
  display: grid;
  gap: 4px;
  max-width: 85%;
}
.messages li.mine {
  justify-self: end;
  text-align: right;
}
.bubble {
  padding: 10px 12px;
  border-radius: var(--radius);
  background: var(--color-surface-alt);
  text-align: left;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
.mine .bubble {
  background: var(--color-primary-light);
  color: #fff;
}
.chat-error {
  margin: 0;
  padding: 0 16px 8px;
}
.composer {
  display: flex;
  gap: 8px;
  padding: 12px 16px;
  border-top: 1px solid var(--color-border);
}
.composer input {
  flex: 1;
  min-width: 0;
  font: inherit;
  padding: 8px 12px;
  border: 1px solid var(--color-border-strong);
  border-radius: var(--radius);
}
</style>
