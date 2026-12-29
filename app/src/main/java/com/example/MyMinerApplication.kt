package com.example

import android.app.Application
import com.example.data.MiningRepository

class MyMinerApplication : Application() {
  lateinit var repository: MiningRepository
    private set

  override fun onCreate() {
    super.onCreate()
    repository = MiningRepository(this)
  }
}
