package com.example.quicknote.fakes

import com.example.quicknote.update.AppUpdateChecker
import com.example.quicknote.update.AppUpdateInfo

class FakeAppUpdateChecker(
    var nextUpdate: AppUpdateInfo? = null
) : AppUpdateChecker {
    override suspend fun checkForUpdate(): AppUpdateInfo? = nextUpdate
}
