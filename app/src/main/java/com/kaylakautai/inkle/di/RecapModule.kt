package com.kaylakautai.inkle.di

import com.kaylakautai.inkle.ui.session.catchup.FirebaseRecapGenerator
import com.kaylakautai.inkle.ui.session.catchup.PrefsRecapAgreement
import com.kaylakautai.inkle.ui.session.catchup.PrefsRecapCache
import com.kaylakautai.inkle.ui.session.catchup.PrefsRecapQuota
import com.kaylakautai.inkle.ui.session.catchup.RecapAgreement
import com.kaylakautai.inkle.ui.session.catchup.RecapCache
import com.kaylakautai.inkle.ui.session.catchup.RecapQuota
import com.kaylakautai.inkle.ui.session.catchup.RecapGenerator
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class RecapModule {

    @Binds
    abstract fun bindRecapGenerator(impl: FirebaseRecapGenerator): RecapGenerator

    @Binds
    abstract fun bindRecapAgreement(impl: PrefsRecapAgreement): RecapAgreement

    @Binds
    abstract fun bindRecapCache(impl: PrefsRecapCache): RecapCache

    @Binds
    abstract fun bindRecapQuota(impl: PrefsRecapQuota): RecapQuota
}
