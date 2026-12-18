
from rest_framework import serializers

from .models import Device, LocationUpdate


class DeviceRegistrationSerializer(serializers.ModelSerializer):

    class Meta:
        model = Device
        fields = ["name", "platform"]


class LocationUpdateSerializer(serializers.ModelSerializer):

    class Meta:
        model = LocationUpdate
        fields = [
            "client_location_id",
            "latitude",
            "longitude",
            "accuracy_meters",
            "battery_level",
            "recorded_at",
        ]

    def validate_latitude(self, value):
        if not -90 <= value <= 90:
            raise serializers.ValidationError(
                "Latitude must be between -90 and 90."
            )
        return value

    def validate_longitude(self, value):
        if not -180 <= value <= 180:
            raise serializers.ValidationError(
                "Longitude must be between -180 and 180."
            )
        return value

    def validate_accuracy_meters(self, value):
        if value is not None and value < 0:
            raise serializers.ValidationError(
                "Accuracy cannot be negative."
            )
        return value

    def validate_battery_level(self, value):
        if value is not None and not 0 <= value <= 100:
            raise serializers.ValidationError(
                "Battery level must be between 0 and 100."
            )
        return value
