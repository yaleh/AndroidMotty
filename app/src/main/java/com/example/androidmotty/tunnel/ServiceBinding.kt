package com.example.androidmotty.tunnel

sealed interface ServiceBinding {
    data object Unbound : ServiceBinding
    data object Binding : ServiceBinding
    data class Bound(val binder: TunnelServiceBinder) : ServiceBinding
}
