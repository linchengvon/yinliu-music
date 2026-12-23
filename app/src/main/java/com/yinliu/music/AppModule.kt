package com.yinliu.music

import android.content.Context
import androidx.room.Room
import com.yinliu.music.data.MusicDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import com.yinliu.music.extension.MusicExtension
import dagger.multibindings.Multibinds
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MusicDatabase =
        Room.databaseBuilder(context, MusicDatabase::class.java, "yinliu_music.db")
            .fallbackToDestructiveMigration()
            .build()

}

/** 公开构建中该集合为空；完整构建由独立模块贡献可选入口。 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ExtensionsModule {
    @Multibinds
    abstract fun musicExtensions(): Set<MusicExtension>
}
