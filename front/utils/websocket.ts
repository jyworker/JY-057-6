/**
 * WebSocket + STOMP 客户端工具类
 * 功能：心跳保活、断线重连、消息订阅、通知推送
 */

const ENV = 'dev'

const WS_BASE_URL = {
  dev: 'ws://localhost:8080/ws',
  prod: 'wss://api.hugmom.com/ws'
}

const HEARTBEAT_INTERVAL = 10000
const RECONNECT_DELAY = 3000
const MAX_RECONNECT_ATTEMPTS = 10

export interface WsNotification {
  notificationId: string
  type: string
  title: string
  content: string
  relatedId?: string
  relatedType?: string
  extraData?: any
  createTime: string
}

export interface NotificationSetting {
  motherReplyEnabled: boolean
  achievementEnabled: boolean
  welfareEnabled: boolean
  doNotDisturbEnabled: boolean
  doNotDisturbStart: string
  doNotDisturbEnd: string
  vibrationEnabled: boolean
  soundEnabled: boolean
}

type MessageHandler = (message: WsNotification) => void

class WebSocketClient {
  private socketTask: WechatMiniprogram.SocketTask | null = null
  private connected: boolean = false
  private reconnectAttempts: number = 0
  private heartbeatTimer: number | null = null
  private reconnectTimer: number | null = null
  private sessionId: string = ''
  private deviceId: string = ''
  private subscribers: Map<string, MessageHandler[]> = new Map()
  private globalHandlers: MessageHandler[] = []

  constructor() {
    this.deviceId = this.getDeviceId()
  }

  private getDeviceId(): string {
    let deviceId = wx.getStorageSync('ws_device_id')
    if (!deviceId) {
      deviceId = 'dev_' + Date.now() + '_' + Math.random().toString(36).substr(2, 9)
      wx.setStorageSync('ws_device_id', deviceId)
    }
    return deviceId
  }

  connect(): Promise<void> {
    return new Promise((resolve, reject) => {
      if (this.connected) {
        resolve()
        return
      }

      const token = wx.getStorageSync('token')
      if (!token) {
        reject(new Error('未登录'))
        return
      }

      const url = `${WS_BASE_URL[ENV]}?token=${token}&deviceId=${this.deviceId}&deviceType=miniprogram`

      try {
        this.socketTask = wx.connectSocket({
          url,
          protocols: ['v12.stomp'],
          fail: (err) => {
            console.error('WebSocket连接失败:', err)
            this.scheduleReconnect()
            reject(err)
          }
        })

        this.socketTask.onOpen(() => {
          console.log('WebSocket连接已建立')
          this.sendStompConnect()
        })

        this.socketTask.onMessage((res) => {
          this.handleStompMessage(res.data as string)
        })

        this.socketTask.onClose(() => {
          console.log('WebSocket连接已关闭')
          this.connected = false
          this.stopHeartbeat()
          this.scheduleReconnect()
        })

        this.socketTask.onError((err) => {
          console.error('WebSocket错误:', err)
          this.connected = false
        })

        setTimeout(() => {
          if (this.connected) {
            resolve()
          } else {
            reject(new Error('连接超时'))
          }
        }, 5000)

      } catch (err) {
        console.error('创建WebSocket失败:', err)
        reject(err)
      }
    })
  }

  private sendStompConnect(): void {
    const token = wx.getStorageSync('token')
    const connectFrame = [
      'CONNECT',
      'accept-version:1.2',
      'heart-beat:10000,10000',
      `Authorization:Bearer ${token}`,
      `deviceId:${this.deviceId}`,
      'deviceType:miniprogram',
      '',
      '\x00'
    ].join('\n')

    this.socketTask?.send({
      data: connectFrame,
      success: () => {
        console.log('STOMP CONNECT帧已发送')
      },
      fail: (err) => {
        console.error('发送STOMP CONNECT失败:', err)
      }
    })
  }

  private handleStompMessage(data: string): void {
    const lines = data.split('\n')
    const command = lines[0]

    if (command === 'CONNECTED') {
      this.connected = true
      this.reconnectAttempts = 0
      this.sessionId = this.extractHeader(lines, 'session')
      console.log('STOMP已连接, sessionId:', this.sessionId)

      this.subscribeToUserQueue()
      this.startHeartbeat()
    } else if (command === 'MESSAGE') {
      const destination = this.extractHeader(lines, 'destination')
      const body = this.extractBody(lines)

      if (body) {
        try {
          const message = JSON.parse(body)
          if (message.type && message.payload) {
            this.handleNotification(message.type, message.payload)
          }
        } catch (e) {
          console.warn('解析消息失败:', e, data)
        }
      }
    } else if (command === 'HEARTBEAT') {
    } else if (command === 'ERROR') {
      console.error('STOMP错误:', data)
    }
  }

  private extractHeader(lines: string[], headerName: string): string {
    for (const line of lines) {
      if (line.startsWith(headerName + ':')) {
        return line.substring(headerName.length + 1).trim()
      }
    }
    return ''
  }

  private extractBody(lines: string[]): string {
    let bodyStart = false
    let body = ''
    for (const line of lines) {
      if (bodyStart) {
        body += line
      } else if (line === '') {
        bodyStart = true
      }
    }
    return body.replace('\x00', '').trim()
  }

  private subscribeToUserQueue(): void {
    const subscribeFrame = [
      'SUBSCRIBE',
      'id:sub-notifications',
      'destination:/user/queue/notifications',
      'ack:auto',
      '',
      '\x00'
    ].join('\n')

    this.socketTask?.send({
      data: subscribeFrame
    })

    const heartbeatSubFrame = [
      'SUBSCRIBE',
      'id:sub-heartbeat',
      'destination:/user/queue/heartbeat',
      'ack:auto',
      '',
      '\x00'
    ].join('\n')

    this.socketTask?.send({
      data: heartbeatSubFrame
    })

    console.log('已订阅通知队列')
  }

  private startHeartbeat(): void {
    this.stopHeartbeat()
    this.heartbeatTimer = setInterval(() => {
      if (this.connected) {
        this.sendHeartbeat()
      }
    }, HEARTBEAT_INTERVAL) as unknown as number
  }

  private stopHeartbeat(): void {
    if (this.heartbeatTimer) {
      clearInterval(this.heartbeatTimer)
      this.heartbeatTimer = null
    }
  }

  private sendHeartbeat(): void {
    const heartbeatFrame = [
      'SEND',
      'destination:/app/heartbeat',
      'content-type:application/json',
      '',
      JSON.stringify({ sessionId: this.sessionId }),
      '\x00'
    ].join('\n')

    this.socketTask?.send({
      data: heartbeatFrame,
      fail: () => {
        console.warn('发送心跳失败')
      }
    })
  }

  private scheduleReconnect(): void {
    if (this.reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
      console.warn('达到最大重连次数，停止重连')
      return
    }

    if (this.reconnectTimer) {
      clearTimeout(this.reconnectTimer)
    }

    this.reconnectAttempts++
    const delay = RECONNECT_DELAY * Math.min(this.reconnectAttempts, 5)

    console.log(`将在 ${delay}ms 后尝试第 ${this.reconnectAttempts} 次重连`)

    this.reconnectTimer = setTimeout(() => {
      this.connect().catch(() => {
        console.log('重连失败，将继续重试')
      })
    }, delay) as unknown as number
  }

  private handleNotification(type: string, payload: any): void {
    const notification: WsNotification = {
      notificationId: payload.notificationId || '',
      type: type,
      title: payload.title || '',
      content: payload.content || '',
      relatedId: payload.relatedId,
      relatedType: payload.relatedType,
      extraData: payload.extraData ? JSON.parse(payload.extraData) : undefined,
      createTime: payload.createTime || new Date().toISOString()
    }

    this.globalHandlers.forEach(handler => {
      try {
        handler(notification)
      } catch (e) {
        console.error('全局消息处理器错误:', e)
      }
    })

    const handlers = this.subscribers.get(type)
    if (handlers) {
      handlers.forEach(handler => {
        try {
          handler(notification)
        } catch (e) {
          console.error('消息处理器错误:', e)
        }
      })
    }

    if (type === 'MOTHER_REPLY') {
      this.showNotification(notification, '收到妈妈的新回复啦')
    } else if (type === 'ACHIEVEMENT_UNLOCKED') {
      this.showNotification(notification, '恭喜解锁新成就！')
    } else if (type === 'WELFARE_CONTRIBUTION') {
      this.showNotification(notification, '公益贡献值有更新')
    }
  }

  private showNotification(notification: WsNotification, defaultTitle: string): void {
    const setting = this.getNotificationSetting()
    if (setting?.doNotDisturbEnabled && this.isDoNotDisturbTime(setting)) {
      console.log('当前处于免打扰时段，不显示通知')
      return
    }

    if (setting?.vibrationEnabled) {
      wx.vibrateShort({
        type: 'light'
      }).catch(() => {})
    }

    wx.showToast({
      title: notification.title || defaultTitle,
      icon: 'none',
      duration: 2000
    })
  }

  private isDoNotDisturbTime(setting: NotificationSetting): boolean {
    const now = new Date()
    const currentHour = now.getHours()
    const currentMinute = now.getMinutes()
    const currentTime = currentHour * 60 + currentMinute

    const [startHour, startMinute] = setting.doNotDisturbStart.split(':').map(Number)
    const [endHour, endMinute] = setting.doNotDisturbEnd.split(':').map(Number)

    const startTime = startHour * 60 + startMinute
    const endTime = endHour * 60 + endMinute

    if (startTime < endTime) {
      return currentTime >= startTime && currentTime <= endTime
    } else {
      return currentTime >= startTime || currentTime <= endTime
    }
  }

  private getNotificationSetting(): NotificationSetting | null {
    try {
      return wx.getStorageSync('notification_setting')
    } catch (e) {
      return null
    }
  }

  subscribe(type: string, handler: MessageHandler): void {
    if (!this.subscribers.has(type)) {
      this.subscribers.set(type, [])
    }
    this.subscribers.get(type)!.push(handler)
  }

  unsubscribe(type: string, handler?: MessageHandler): void {
    if (!handler) {
      this.subscribers.delete(type)
      return
    }
    const handlers = this.subscribers.get(type)
    if (handlers) {
      const index = handlers.indexOf(handler)
      if (index > -1) {
        handlers.splice(index, 1)
      }
    }
  }

  onMessage(handler: MessageHandler): void {
    this.globalHandlers.push(handler)
  }

  offMessage(handler: MessageHandler): void {
    const index = this.globalHandlers.indexOf(handler)
    if (index > -1) {
      this.globalHandlers.splice(index, 1)
    }
  }

  disconnect(): void {
    this.stopHeartbeat()
    if (this.reconnectTimer) {
      clearTimeout(this.reconnectTimer)
      this.reconnectTimer = null
    }
    if (this.socketTask) {
      const disconnectFrame = [
        'DISCONNECT',
        '',
        '\x00'
      ].join('\n')
      this.socketTask.send({ data: disconnectFrame })
      this.socketTask.close()
      this.socketTask = null
    }
    this.connected = false
    this.subscribers.clear()
    this.globalHandlers = []
    console.log('WebSocket已断开连接')
  }

  isConnected(): boolean {
    return this.connected
  }

  getSessionId(): string {
    return this.sessionId
  }
}

export const wsClient = new WebSocketClient()
