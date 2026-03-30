package vpg.cloudtrading.dhan.util;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.URL;
import java.util.Enumeration;
import java.util.Optional;

/**
 * Utility class for network-related operations.
 * 
 * Provides methods to retrieve IPv6 addresses from EC2 instances.
 */
public class NetworkUtils {
    
    private static final Logger logger = LoggerFactory.getLogger(NetworkUtils.class);
    
    private NetworkUtils() {
        // Utility class, prevent instantiation
    }
    
    /**
     * Get the IPv6 address of the current EC2 instance.
     * 
     * Tries multiple methods:
     * 1. EC2 metadata service (preferred for EC2 instances)
     * 2. Network interfaces (fallback for local testing)
     * 
     * @return the IPv6 address, or empty if not found
     */
    public static Optional<String> getInstanceIpv6Address() {
        // Try EC2 metadata service first
        Optional<String> metadataIpv6 = getIpv6FromMetadata();
        if (metadataIpv6.isPresent()) {
            return metadataIpv6;
        }
        
        // Fallback to network interfaces
        return getIpv6FromNetworkInterfaces();
    }
    
    /**
     * Get IPv6 address from EC2 metadata service.
     * 
     * @return the IPv6 address from metadata, or empty if not available
     */
    private static Optional<String> getIpv6FromMetadata() {
        try {
            // EC2 metadata service endpoint for IPv6
            String metadataUrl = "http://169.254.169.254/latest/meta-data/network/interfaces/macs/";
            
            // Get MAC address first
            URL macUrl = new URL(metadataUrl);
            BufferedReader macReader = new BufferedReader(new InputStreamReader(macUrl.openStream()));
            String mac = macReader.readLine();
            macReader.close();
            
            if (mac != null && !mac.isEmpty()) {
                // Get IPv6 addresses for this MAC
                String ipv6Url = metadataUrl + mac + "ipv6s";
                URL url = new URL(ipv6Url);
                BufferedReader reader = new BufferedReader(new InputStreamReader(url.openStream()));
                String ipv6 = reader.readLine();
                reader.close();
                
                if (ipv6 != null && !ipv6.isEmpty()) {
                    logger.info("Retrieved IPv6 from EC2 metadata: {}", ipv6);
                    return Optional.of(ipv6);
                }
            }
        } catch (Exception e) {
            logger.debug("Could not retrieve IPv6 from EC2 metadata: {}", e.getMessage());
        }
        
        return Optional.empty();
    }
    
    /**
     * Get IPv6 address from network interfaces.
     * 
     * Returns the first non-link-local, non-loopback IPv6 address found.
     * 
     * @return the IPv6 address, or empty if not found
     */
    private static Optional<String> getIpv6FromNetworkInterfaces() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            
            while (interfaces.hasMoreElements()) {
                NetworkInterface networkInterface = interfaces.nextElement();
                
                // Skip loopback and inactive interfaces
                if (networkInterface.isLoopback() || !networkInterface.isUp()) {
                    continue;
                }
                
                Enumeration<InetAddress> addresses = networkInterface.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    
                    // Check if it's IPv6
                    if (address instanceof Inet6Address) {
                        Inet6Address ipv6Address = (Inet6Address) address;
                        
                        // Skip link-local and loopback addresses
                        if (!ipv6Address.isLinkLocalAddress() && !ipv6Address.isLoopbackAddress()) {
                            String ipv6 = ipv6Address.getHostAddress();
                            
                            // Remove zone ID if present (e.g., %eth0)
                            int percentIndex = ipv6.indexOf('%');
                            if (percentIndex > 0) {
                                ipv6 = ipv6.substring(0, percentIndex);
                            }
                            
                            logger.info("Retrieved IPv6 from network interface {}: {}", 
                                networkInterface.getName(), ipv6);
                            return Optional.of(ipv6);
                        }
                    }
                }
            }
        } catch (Exception e) {
            logger.error("Error retrieving IPv6 from network interfaces", e);
        }
        
        return Optional.empty();
    }
}
