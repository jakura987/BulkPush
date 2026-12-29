package com.intellizon.bulkpush.transport.communication.di

import dagger.BindsInstance
import dagger.hilt.DefineComponent
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Classname: ICommunicationComponent </p>
 * Created by Lenovo on 2024/12/6.
 */
@CommunicationScope
@DefineComponent(parent = SingletonComponent::class)
interface ICommunicationComponent {

    data class Configuration(
        val sn: String,
        val devicesCount: Int
    )

    @DefineComponent.Builder
    interface Builder {
        @BindsInstance
        fun feedConfiguration(
            configuration: Configuration
        ): Builder

        fun build(): ICommunicationComponent
    }

    @Singleton
    class Manager @Inject constructor(
        private val builder: Builder
    ) {
        private var component: ICommunicationComponent? = null
        fun start(configuration: Configuration) {
            synchronized(this) {
                component = builder
                    .feedConfiguration(configuration)
                    .build()
            }
        }

        fun fetchComponent(): ICommunicationComponent {
            synchronized(this) {
                return component ?: throw IllegalStateException("CommunicationComponent has not been started.")
            }
        }
    }
}
