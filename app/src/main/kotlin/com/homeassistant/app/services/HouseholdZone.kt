package com.homeassistant.app.services

import java.time.ZoneId

/** The time zone the households live in, by which days such as today and tomorrow are told. */
internal val HOUSEHOLD_ZONE: ZoneId = ZoneId.of("Asia/Seoul")
