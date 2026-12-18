package com.example.network

import io.ktor.client.engine.HttpClientEngineFactory

// OkHttp on Android, NSURLSession (Darwin) on iOS.
expect fun platformHttpEngine(): HttpClientEngineFactory<*>
