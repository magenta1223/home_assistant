package com.homeassistant.platform.notification.port.outbound

import com.homeassistant.sharedkernel.UserId

/** 받는 사람의 열려 있는 화면에 알림이 바뀌었다고 알린다. 어느 알림인지는 알리지 않는다. */
fun interface NotificationChangeSignal {
    /** 호출한 쪽의 transaction이 commit되면 [recipients]의 열려 있는 화면에 알린다. transaction이 없으면 바로 알린다. */
    fun tellAfterCommit(recipients: Set<UserId>)
}
