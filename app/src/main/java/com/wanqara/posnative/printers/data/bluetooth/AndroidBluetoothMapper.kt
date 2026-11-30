package com.wanqara.posnative.printers.data.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import com.wanqara.posnative.printers.domain.models.BluetoothDomain

@SuppressLint("MissingPermission")
fun BluetoothDevice.toBluetoothDomain(): BluetoothDomain {
    return BluetoothDomain(
        name = name,
        address = address
    )
}