package me.mallows.kanade.playback

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import me.mallows.kanade.audio.DspChain

@Module
@InstallIn(SingletonComponent::class)
object AudioModule {

  @Provides
  @Singleton
  fun provideDspChain(): DspChain = DspChain()
}
