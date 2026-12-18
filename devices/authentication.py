import hashlib

from django.utils import timezone
from rest_framework.authentication import BaseAuthentication
from rest_framework.exceptions import AuthenticationFailed

from .models import Device


class DeviceTokenAuthentication(BaseAuthentication):

    def authenticate(self, request):
        header = request.headers.get("Authorization", "")

        if not header.startswith("Bearer "):
            return None

        token = header[7:].strip()

        if not token:
            raise AuthenticationFailed("Missing device token.")

        token_hash = hashlib.sha256(
            token.encode("utf-8")
        ).hexdigest()

        try:
            device = Device.objects.get(
                token_hash=token_hash,
                is_active=True
            )
        except Device.DoesNotExist:
            raise AuthenticationFailed("Invalid device token.")

        device.last_seen = timezone.now()
        device.save(update_fields=["last_seen"])

        return (device, None)

    def authenticate_header(self, request):
        return "Bearer"