package com.kaylakautai.inkle.di

import com.kaylakautai.inkle.ui.session.catchup.PrefsRecapAgreement
import com.kaylakautai.inkle.ui.session.catchup.RecapAgreement
import com.kaylakautai.inkle.ui.session.catchup.RecapGenerator
import com.kaylakautai.inkle.ui.session.catchup.UnavailableRecapGenerator
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class RecapModule {

    @Binds
    abstract fun bindRecapGenerator(impl: UnavailableRecapGenerator): RecapGenerator

    @Binds
    abstract fun bindRecapAgreement(impl: PrefsRecapAgreement): RecapAgreement
}
