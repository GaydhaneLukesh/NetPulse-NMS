package com.netpulse.nms.exception;

import lombok.Getter;

@Getter
public final class SubnetException extends IllegalArgumentException {

    private final SubnetErrorCode errorCode;

    private SubnetException(SubnetErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public static SubnetException invalidCidrFormat(String subnet) {
        return new SubnetException(SubnetErrorCode.INVALID_CIDR_FORMAT,
                "Subnet must be in CIDR format, e.g. 192.168.1.0/24. Got: " + subnet);
    }

    public static SubnetException invalidPrefixLength(String rawPrefix) {
        return new SubnetException(SubnetErrorCode.INVALID_PREFIX_LENGTH,
                "CIDR prefix must be a number between 0 and 32. Got: " + rawPrefix);
    }

    public static SubnetException invalidIpFormat(String ipAddress) {
        return new SubnetException(SubnetErrorCode.INVALID_IP_FORMAT,
                "Invalid IPv4 address, expected 4 dot-separated octets. Got: " + ipAddress);
    }

    public static SubnetException invalidOctetRange(String octet) {
        return new SubnetException(SubnetErrorCode.INVALID_OCTET_RANGE,
                "Invalid IPv4 octet, must be a number between 0 and 255. Got: " + octet);
    }

    public static SubnetException unsupportedIpVersion(String subnet) {
        return new SubnetException(SubnetErrorCode.UNSUPPORTED_IP_VERSION,
                "No registered generator supports this subnet format: " + subnet);
    }
}
