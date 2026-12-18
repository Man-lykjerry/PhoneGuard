import hashlib
import secrets
import hmac

from django.shortcuts import render
from django.contrib.admin.views.decorators import staff_member_required
from django.conf import settings
from django.utils import timezone
from django.shortcuts import get_object_or_404

from rest_framework import status
from rest_framework.permissions import AllowAny, IsAdminUser, IsAuthenticated
from rest_framework.response import Response
from rest_framework.views import APIView

from .authentication import DeviceTokenAuthentication
from .models import Device, LocationUpdate
from .serializers import (
    DeviceRegistrationSerializer,
    LocationUpdateSerializer,
)


class DeviceRegistrationView(APIView):
    authentication_classes = []
    permission_classes = [AllowAny]

    def post(self, request):

        enrollment_code = settings.PHONEGUARD_ENROLLMENT_CODE
        supplied_code = request.headers.get(
            "X-Enrollment-Code", ""
        )

        if not enrollment_code:
            return Response(
                {"error": "Device registration is not configured."},
                status=status.HTTP_503_SERVICE_UNAVAILABLE
            )

        if not hmac.compare_digest(
            supplied_code,
            enrollment_code
        ):
            return Response(
                {"error": "Invalid enrollment code."},
                status=status.HTTP_403_FORBIDDEN
            )

        serializer = DeviceRegistrationSerializer(
            data=request.data
        )

        serializer.is_valid(raise_exception=True)

        token = secrets.token_urlsafe(32)

        token_hash = hashlib.sha256(
            token.encode("utf-8")
        ).hexdigest()

        device = serializer.save(token_hash=token_hash)

        return Response(
            {
                "message": "Device registered successfully.",
                "device_id": str(device.device_id),
                "device_token": token,
                "warning": "Store this token securely. It will not be shown again."
            },
            status=status.HTTP_201_CREATED
        )



class LocationUpdateView(APIView):
    authentication_classes = [DeviceTokenAuthentication]
    permission_classes = [IsAuthenticated]

    def post(self, request):

        serializer = LocationUpdateSerializer(
            data=request.data
        )

        serializer.is_valid(raise_exception=True)

        location_data = serializer.validated_data
        client_location_id = location_data.pop(
            "client_location_id"
        )

        location, created = LocationUpdate.objects.get_or_create(
            device=request.user,
            client_location_id=client_location_id,
            defaults=location_data
        )

        return Response(
            {
                "message": (
                    "Location received successfully."
                    if created
                    else "Location was already received."
                ),
                "location_id": location.id,
                "device_id": str(request.user.device_id),
                "received_at": location.received_at,
                "duplicate": not created
            },
            status=(
                status.HTTP_201_CREATED
                if created
                else status.HTTP_200_OK
            )
        )





class DeviceListView(APIView):
    permission_classes = [IsAdminUser]

    def get(self, request):
        devices = Device.objects.all().order_by("-created_at")

        data = []

        for device in devices:
            latest = device.locations.first()

            data.append({
                "device_id": str(device.device_id),
                "name": device.name,
                "platform": device.platform,
                "created_at": device.created_at,
                "last_seen": device.last_seen,
                "is_active": device.is_active,
                "last_location": {
                    "latitude": latest.latitude,
                    "longitude": latest.longitude,
                    "accuracy_meters": latest.accuracy_meters,
                    "battery_level": latest.battery_level,
                    "recorded_at": latest.recorded_at,
                } if latest else None
            })

        return Response(data)


class DeviceLocationHistoryView(APIView):
    permission_classes = [IsAdminUser]

    def get(self, request, device_id):
        device = get_object_or_404(
            Device,
            device_id=device_id
        )

        locations = device.locations.all()

        data = []

        for location in locations:
            data.append({
                "id": location.id,
                "latitude": location.latitude,
                "longitude": location.longitude,
                "accuracy_meters": location.accuracy_meters,
                "battery_level": location.battery_level,
                "recorded_at": location.recorded_at,
                "received_at": location.received_at,
            })

        return Response({
            "device_id": str(device.device_id),
            "device_name": device.name,
            "count": len(data),
            "locations": data,
        })


@staff_member_required(login_url="/admin/login/")
def dashboard(request):
    return render(request, "dashboard.html")
