package com.aritxonly.bdfun

import android.os.Bundle
import com.aritxonly.bdfun.setSessionContent as setContent

class MessageActivity : BdFunActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.ensure(applicationContext)
        setContent { MessageCenterHost(onBack = { finish() }) }
    }
}
