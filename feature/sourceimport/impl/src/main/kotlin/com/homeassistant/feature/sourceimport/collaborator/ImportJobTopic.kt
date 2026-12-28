package com.homeassistant.feature.sourceimport.collaborator

import com.homeassistant.platform.liveupdate.api.domain.LiveUpdateTopic

/** An import job was queued or came further, which its submitter's open pages show. */
internal val IMPORT_JOBS = LiveUpdateTopic("import-jobs")
