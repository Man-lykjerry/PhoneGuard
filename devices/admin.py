from django.contrib import admin

from .models import Device, LocationUpdate


@admin.register(Device)
class DeviceAdmin(admin.ModelAdmin):
    list_display = (
        "name",
        "platform",
        "created_at",
        "last_seen",
        "is_active",
    )

    search_fields = ("name", "device_id")
    list_filter = ("platform", "is_active")


@admin.register(LocationUpdate)
class LocationUpdateAdmin(admin.ModelAdmin):
    list_display = (
        "device",
        "latitude",
        "longitude",
        "battery_level",
        "recorded_at",
        "received_at",
    )

    list_filter = ("device",)