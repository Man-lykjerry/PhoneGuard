from django.urls import path

from .views import (
    DeviceRegistrationView,
    LocationUpdateView,
    DeviceListView,
    DeviceLocationHistoryView,
    dashboard,
)

urlpatterns = [
    path("dashboard/", dashboard, name="dashboard"),
    path("devices/register/", DeviceRegistrationView.as_view(), name="device-register"),
    path("locations/", LocationUpdateView.as_view(), name="location-update"),
    path("devices/", DeviceListView.as_view(), name="device-list"),
    path("devices/<uuid:device_id>/history/", DeviceLocationHistoryView.as_view(), name="device-location-history"),
]