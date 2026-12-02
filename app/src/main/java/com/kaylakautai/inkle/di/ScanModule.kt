package com.kaylakautai.inkle.di

import com.kaylakautai.inkle.ui.search.CoverTextReader
import com.kaylakautai.inkle.ui.search.MlKitCoverTextReader
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class ScanModule {

    @Binds
    abstract fun bindCoverTextReader(impl: MlKitCoverTextReader): CoverTextReader
}
