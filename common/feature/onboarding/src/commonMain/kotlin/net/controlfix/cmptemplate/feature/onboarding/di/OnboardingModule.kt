package net.controlfix.cmptemplate.feature.onboarding.di

import net.controlfix.cmptemplate.feature.onboarding.ui.OnboardingViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val featureOnboardingModule = module {
    viewModelOf(::OnboardingViewModel)
}
