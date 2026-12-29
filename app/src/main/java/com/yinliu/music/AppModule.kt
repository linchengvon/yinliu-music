package com.yinliu.music

import android.content.Context
import androidx.room.Room
import com.yinliu.music.data.MusicDatabase
import com.yinliu.music.data.MIGRATION_1_2
import com.yinliu.music.data.MIGRATION_2_3
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import com.yinliu.music.extension.MusicExtension
import com.yinliu.music.extension.DownloadedMetadataProcessor
import dagger.multibindings.Multibinds
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MusicDatabase =
        Room.databaseBuilder(context, MusicDatabase::class.java, "yinliu_music.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()

}

/** 公开构建中该集合为空；完整构建由独立模块贡献可选入口。 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ExtensionsModule {
    @Multibinds
    abstract fun musicExtensions(): Set<MusicExtension>

    @Multibinds
    abstract fun downloadedMetadataProcessors(): Set<DownloadedMetadataProcessor>
}
