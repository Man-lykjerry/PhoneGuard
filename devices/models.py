
import uuid

from django.db import models


class Device(models.Model):
    PLATFORM_CHOICES = [
        ("android", "Android"),
    ]

    device_id = models.UUIDField(
        primary_key=True,
        default=uuid.uuid4,
        editable=False
    )

    name = models.CharField(max_length=100)

    platform = models.CharField(
        max_length=20,
        choices=PLATFORM_CHOICES,
        default="android"
    )

    # Store only the SHA-256 hash of the device's secret token.
    token_hash = models.CharField(
        max_length=64,
        unique=True
    )

    created_at = models.DateTimeField(auto_now_add=True)

    last_seen = models.DateTimeField(
        null=True,
        blank=True
    )

    is_active = models.BooleanField(default=True)

    @property
    def is_authenticated(self):
        return self.is_active

    @property
    def is_anonymous(self):
        return not self.is_active

    def __str__(self):
        return self.name


class LocationUpdate(models.Model):
    device = models.ForeignKey(
        Device,
        on_delete=models.CASCADE,
        related_name="locations"
    )

    client_location_id = models.UUIDField(
        null=True,
        blank=True
    )

    latitude = models.FloatField()

    longitude = models.FloatField()

    accuracy_meters = models.FloatField(
        null=True,
        blank=True
    )

    battery_level = models.PositiveSmallIntegerField(
        null=True,
        blank=True
    )

    recorded_at = models.DateTimeField()

    received_at = models.DateTimeField(auto_now_add=True)

    class Meta:
        ordering = ["-recorded_at"]
        indexes = [
            models.Index(
                fields=["device", "-recorded_at"],
                name="device_location_time_idx"
            )
        ]
        constraints = [
            models.UniqueConstraint(
                fields=["device", "client_location_id"],
                name="unique_device_client_location"
            )
        ]

    def __str__(self):
        return f"{self.device.name} - {self.recorded_at}"
