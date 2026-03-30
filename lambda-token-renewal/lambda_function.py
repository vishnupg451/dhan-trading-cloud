import os
import json
import logging
from datetime import datetime

import boto3
import pyotp
import requests
import pytz

# Configure logging
logger = logging.getLogger()
logger.setLevel(logging.INFO)

# Initialize clients
ssm_client = boto3.client('ssm')

def get_parameter(parameter_path: str, decrypt: bool = True) -> str:
    """Get parameter from Parameter Store."""
    response = ssm_client.get_parameter(
        Name=parameter_path,
        WithDecryption=decrypt
    )
    return response['Parameter']['Value']

def get_environment() -> str:
    """
    Read environment from Parameter Store.
    
    Returns:
        str: Environment name (e.g., 'prod', 'dev')
    
    Raises:
        Exception: If parameter not found or read fails
    """
    parameter_path = "/dhan-trading/global/environment"
    try:
        env = get_parameter(parameter_path, decrypt=False)
        logger.info(f"Environment: {env}")
        return env
    except Exception as e:
        logger.error(f"Failed to read environment from {parameter_path}: {str(e)}")
        raise Exception(f"Failed to read environment from {parameter_path}: {str(e)}")

def get_trading_calendar() -> dict:
    """
    Read trading calendar from Parameter Store.
    
    Returns:
        dict: Trading calendar JSON structure with year/month/day hierarchy
    
    Raises:
        Exception: If parameter not found or JSON parsing fails
    """
    parameter_path = "/dhan-trading/global/trading-calendar"
    try:
        calendar_json = get_parameter(parameter_path, decrypt=False)
        calendar = json.loads(calendar_json)
        logger.info(f"Trading calendar loaded with {len(calendar)} years")
        return calendar
    except ssm_client.exceptions.ParameterNotFound:
        logger.warn(f"Trading calendar not found at {parameter_path}, returning empty calendar")
        return {}
    except json.JSONDecodeError as e:
        logger.error(f"Failed to parse trading calendar JSON: {str(e)}")
        raise Exception(f"Failed to parse trading calendar JSON: {str(e)}")
    except Exception as e:
        logger.error(f"Failed to read trading calendar from {parameter_path}: {str(e)}")
        raise Exception(f"Failed to read trading calendar from {parameter_path}: {str(e)}")

def get_client_list(env: str) -> list:
    """
    Read client list from Parameter Store.
    
    Args:
        env: Environment name (e.g., 'prod', 'dev')
    
    Returns:
        list: List of client IDs
    
    Raises:
        Exception: If parameter not found or JSON parsing fails
    """
    parameter_path = f"/dhan-trading/{env}/clients/list"
    try:
        clients_json = get_parameter(parameter_path, decrypt=True)
        client_ids = json.loads(clients_json)
        logger.info(f"Found {len(client_ids)} clients in environment '{env}'")
        return client_ids
    except ssm_client.exceptions.ParameterNotFound:
        logger.warn(f"Client list not found at {parameter_path}, returning empty list")
        return []
    except json.JSONDecodeError as e:
        logger.error(f"Failed to parse client list JSON: {str(e)}")
        raise Exception(f"Failed to parse client list JSON: {str(e)}")
    except Exception as e:
        logger.error(f"Failed to read client list from {parameter_path}: {str(e)}")
        raise Exception(f"Failed to read client list from {parameter_path}: {str(e)}")

def get_client_config(env: str, client_id: str) -> dict:
    """
    Read client configuration from Parameter Store.
    
    Args:
        env: Environment name (e.g., 'prod', 'dev')
        client_id: Client ID
    
    Returns:
        dict: Client configuration including accessToken, pin, totpSecret, etc.
    
    Raises:
        Exception: If parameter not found or JSON parsing fails
    
    Security: Never logs sensitive data (PIN, TOTP secret, access token)
    """
    parameter_path = f"/dhan-trading/{env}/{client_id}/config"
    try:
        config_json = get_parameter(parameter_path, decrypt=True)
        config = json.loads(config_json)
        logger.debug(f"Client config loaded for client_id={client_id}")
        return config
    except ssm_client.exceptions.ParameterNotFound:
        logger.error(f"Client config not found: client_id={client_id}, path={parameter_path}")
        raise Exception(f"Client config not found at {parameter_path}")
    except json.JSONDecodeError as e:
        logger.error(f"Failed to parse client config JSON: client_id={client_id}, error={str(e)}")
        raise Exception(f"Failed to parse client config JSON: {str(e)}")
    except Exception as e:
        logger.error(f"Failed to read client config: client_id={client_id}, error={str(e)}")
        raise Exception(f"Failed to read client config from {parameter_path}: {str(e)}")

def is_trading_day(calendar: dict, date: datetime) -> bool:
    """
    Check if the given date is a trading day according to the calendar.
    
    Args:
        calendar: Trading calendar JSON structure with year/month/day hierarchy
        date: Date to check (timezone-aware datetime in IST)
    
    Returns:
        bool: True if date is a trading day, False otherwise
    
    Notes:
        - Returns False if date not present in calendar
        - Returns False if trading=false for the date
        - Uses Asia/Kolkata (IST) timezone for date operations
    """
    # Ensure date is in IST timezone
    ist = pytz.timezone('Asia/Kolkata')
    if date.tzinfo is None:
        date = ist.localize(date)
    else:
        date = date.astimezone(ist)
    
    # Extract year, month, day as strings
    year = str(date.year)
    month = str(date.month).zfill(2)  # Zero-pad to 2 digits
    day = str(date.day).zfill(2)      # Zero-pad to 2 digits
    
    # Navigate calendar structure: calendar[year][month][day]
    try:
        day_config = calendar.get(year, {}).get(month, {}).get(day, {})
        
        # If date not present in calendar, return False
        if not day_config:
            logger.info(f"Date {year}-{month}-{day} not found in calendar, not a trading day")
            return False
        
        # Check trading flag
        is_trading = day_config.get('trading', False)
        
        if is_trading:
            logger.info(f"Date {year}-{month}-{day} is a trading day")
        else:
            logger.info(f"Date {year}-{month}-{day} is not a trading day (trading=false)")
        
        return is_trading
        
    except Exception as e:
        logger.error(f"Error checking trading day for {year}-{month}-{day}: {str(e)}")
        return False

def get_totp_code(secret: str) -> str:
    """Generate TOTP code using pyotp library."""
    totp = pyotp.TOTP(secret)
    return totp.now()

def renew_token(client_id: str, pin: str, totp: str) -> dict:
    """
    Call Dhan API authentication endpoint to renew access token.
    
    Args:
        client_id: Dhan client ID
        pin: 6-digit PIN
        totp: 6-digit TOTP code
    
    Returns:
        dict: Response containing:
            - accessToken: New access token
            - expiryTime: Token expiry timestamp (ISO 8601)
            - validity: Token validity duration in seconds
    
    Raises:
        Exception: If API call fails (401/403, network timeout, etc.)
    
    Security: Never logs sensitive data (PIN, TOTP, access token)
    Requirements: 2.3, 2.4, 2.5, 9.1, 9.6
    """
    # SECURITY: Do not log PIN, TOTP, or access token
    url = f"https://auth.dhan.co/app/generateAccessToken?dhanClientId={client_id}&pin={pin}&totp={totp}"
    
    try:
        logger.debug(f"Calling Dhan API for token renewal: client_id={client_id}")
        
        # Call Dhan API with 30-second timeout
        response = requests.post(url, timeout=30)
        
        # Handle HTTP errors (401/403 authentication failures)
        if response.status_code in [401, 403]:
            error_detail = response.text if response.text else "Authentication failed"
            logger.error(f"Dhan API authentication failed: client_id={client_id}, status={response.status_code}")
            raise Exception(f"Dhan API authentication error ({response.status_code}): {error_detail}")
        
        # Raise for other HTTP errors
        response.raise_for_status()
        
        # Parse JSON response
        data = response.json()
        
        # Log response for debugging (mask sensitive data)
        safe_data = {k: ('***' if k == 'accessToken' else v) for k, v in data.items()}
        logger.info(f"Dhan API response: {safe_data}")
        
        # Extract accessToken and expiryTime
        access_token = data.get('accessToken')
        expiry_time = data.get('expiryTime')
        
        if not access_token:
            logger.error(f"Dhan API response missing accessToken: client_id={client_id}, response={safe_data}")
            raise Exception("Dhan API response missing 'accessToken' field")
        
        if not expiry_time:
            logger.error(f"Dhan API response missing expiryTime: client_id={client_id}")
            raise Exception("Dhan API response missing 'expiryTime' field")
        
        # SECURITY: Do not log access token, only log expiry time
        logger.info(f"Token renewed successfully: client_id={client_id}, expiry={expiry_time}")
        
        return {
            'accessToken': access_token,
            'expiryTime': expiry_time
        }
        
    except requests.exceptions.Timeout:
        logger.error(f"Dhan API request timed out: client_id={client_id}, timeout=30s")
        raise Exception("Dhan API request timed out after 30 seconds")
    except requests.exceptions.ConnectionError as e:
        logger.error(f"Network connection error: client_id={client_id}, error={str(e)}")
        raise Exception(f"Network connection error: {str(e)}")
    except requests.exceptions.HTTPError as e:
        logger.error(f"Dhan API HTTP error: client_id={client_id}, status={e.response.status_code}")
        raise Exception(f"Dhan API HTTP error ({e.response.status_code}): {e.response.text}")
    except json.JSONDecodeError as e:
        logger.error(f"Failed to parse Dhan API response: client_id={client_id}, error={str(e)}")
        raise Exception(f"Failed to parse Dhan API response as JSON: {str(e)}")
    except Exception as e:
        # Re-raise if already our custom exception
        if "Dhan API" in str(e) or "timed out" in str(e) or "Network" in str(e):
            raise
        logger.error(f"Failed to renew token: client_id={client_id}, error={str(e)}")
        raise Exception(f"Failed to renew token: {str(e)}")

def update_client_config(env: str, client_id: str, token: str, expiry: str) -> None:
    """
    Update client configuration in Parameter Store with new token and expiry.
    
    Args:
        env: Environment name (e.g., 'prod', 'dev')
        client_id: Client ID
        token: New access token
        expiry: Token expiry as ISO 8601 string
    
    Raises:
        Exception: If parameter update fails
    
    Security: Never logs sensitive data (access token)
    Requirements: 2.6, 9.1, 9.6
    """
    try:
        # Read current client config to preserve all fields
        client_config = get_client_config(env, client_id)
        
        # Update accessToken and tokenExpiry (preserve all other fields)
        client_config['accessToken'] = token
        client_config['tokenExpiry'] = expiry
        
        # Write back to Parameter Store as SecureString
        config_path = f"/dhan-trading/{env}/{client_id}/config"
        ssm_client.put_parameter(
            Name=config_path,
            Value=json.dumps(client_config, indent=0),
            Type='SecureString',
            Overwrite=True
        )
        
        # SECURITY: Do not log access token, only log expiry time
        logger.info(f"Client config updated: client_id={client_id}, expiry={expiry}")
        
    except Exception as e:
        logger.error(f"Failed to update client config: client_id={client_id}, error={str(e)}")
        raise Exception(f"Failed to update client config for {client_id}: {str(e)}")

def should_skip_renewal(token_expiry: str) -> bool:
    """
    Check if token renewal should be skipped based on current expiry time.
    
    Args:
        token_expiry: Token expiry as ISO 8601 string (or None if not set)
    
    Returns:
        bool: True if renewal should be skipped (token still valid for >2 hours), False otherwise
    
    Requirements: 10.1, 10.2, 10.3
    """
    if not token_expiry:
        # No expiry set, proceed with renewal
        return False
    
    try:
        # Parse ISO 8601 expiry time
        ist = pytz.timezone('Asia/Kolkata')
        expiry_datetime = datetime.fromisoformat(token_expiry)
        
        # Ensure expiry is timezone-aware
        if expiry_datetime.tzinfo is None:
            expiry_datetime = ist.localize(expiry_datetime)
        else:
            expiry_datetime = expiry_datetime.astimezone(ist)
        
        # Get current time in IST
        current_time = datetime.now(ist)
        
        # Calculate time until expiry
        time_until_expiry = expiry_datetime - current_time
        
        # Skip renewal if token expires more than 2 hours in the future
        two_hours_in_seconds = 2 * 60 * 60
        
        if time_until_expiry.total_seconds() > two_hours_in_seconds:
            return True
        
        return False
        
    except Exception as e:
        # If parsing fails, proceed with renewal to be safe
        logger.warn(f"Error parsing token expiry '{token_expiry}': {str(e)}. Proceeding with renewal.")
        return False

def renew_token_for_client(client_id: str, env: str) -> dict:
    """
    Renew token for a single client.
    
    Args:
        client_id: Client ID
        env: Environment name
    
    Returns:
        dict: Result with status (success/failed/skipped) and details
    
    Security: Never logs sensitive data (PIN, TOTP secret, access token)
    Requirements: 1.7, 2.7, 9.1, 9.2, 9.6
    """
    try:
        # Get client config using dedicated function
        client_config = get_client_config(env, client_id)
        
        # Check if client is enabled (Requirement 1.7: Process only enabled clients)
        enabled = client_config.get('enabled', True)  # Default to True for backward compatibility
        if not enabled:
            logger.info(f"Skipping disabled client: client_id={client_id}")
            return {
                'clientId': client_id,
                'status': 'skipped',
                'reason': 'Client is disabled'
            }
        
        # Check if token renewal should be skipped (idempotency check)
        token_expiry = client_config.get('tokenExpiry')
        if should_skip_renewal(token_expiry):
            logger.info(f"Skipping token renewal (still valid): client_id={client_id}, expiry={token_expiry}")
            return {
                'clientId': client_id,
                'status': 'skipped',
                'reason': f'Token still valid until {token_expiry}'
            }
        
        # Read PIN and TOTP secret from separate parameters (not in config JSON)
        # SECURITY: Do not log PIN or TOTP secret values
        pin = None
        totp_secret = None
        
        try:
            pin_path = f"/dhan-trading/{env}/{client_id}/pin"
            pin = get_parameter(pin_path, decrypt=True)
        except ssm_client.exceptions.ParameterNotFound:
            logger.debug(f"PIN not found: client_id={client_id}")
        except Exception as e:
            logger.warn(f"Error reading PIN: client_id={client_id}, error={str(e)}")
        
        try:
            totp_path = f"/dhan-trading/{env}/{client_id}/totp-secret"
            totp_secret = get_parameter(totp_path, decrypt=True)
        except ssm_client.exceptions.ParameterNotFound:
            logger.debug(f"TOTP secret not found: client_id={client_id}")
        except Exception as e:
            logger.warn(f"Error reading TOTP secret: client_id={client_id}, error={str(e)}")
        
        if not pin or not totp_secret:
            logger.warn(f"Missing credentials: client_id={client_id}, has_pin={bool(pin)}, has_totp={bool(totp_secret)}")
            return {
                'clientId': client_id,
                'status': 'skipped',
                'reason': 'Missing PIN or TOTP secret'
            }
        
        # Generate TOTP code (SECURITY: Do not log TOTP code)
        totp_code = get_totp_code(totp_secret)
        
        # Renew token via Dhan API
        logger.info(f"Renewing token: client_id={client_id}")
        token_response = renew_token(client_id, pin, totp_code)
        
        # Update client config using dedicated function
        update_client_config(
            env=env,
            client_id=client_id,
            token=token_response['accessToken'],
            expiry=token_response['expiryTime']
        )
        
        expiry = token_response.get('expiryTime', 'unknown')
        logger.info(f"Token renewal successful: client_id={client_id}, expiry={expiry}")
        
        return {
            'clientId': client_id,
            'status': 'success',
            'expiry': expiry
        }
        
    except Exception as e:
        # Requirement 2.7, 9.2: Continue processing remaining clients after errors
        error_msg = str(e)
        timestamp = datetime.now(pytz.timezone('Asia/Kolkata')).isoformat()
        
        if "not found" in error_msg.lower():
            logger.warn(f"Client not found: client_id={client_id}, error={error_msg}, timestamp={timestamp}")
            return {
                'clientId': client_id,
                'status': 'skipped',
                'reason': error_msg
            }
        else:
            logger.error(f"Token renewal failed: client_id={client_id}, error={error_msg}, timestamp={timestamp}")
            return {
                'clientId': client_id,
                'status': 'failed',
                'error': error_msg
            }
    """
    Renew token for a single client.
    
    Args:
        client_id: Client ID
        env: Environment name
    
    Returns:
        dict: Result with status (success/failed/skipped) and details
    
    Requirements: 1.7, 2.7, 9.2
    """
    try:
        # Get client config using dedicated function
        client_config = get_client_config(env, client_id)
        
        # Check if client is enabled (Requirement 1.7: Process only enabled clients)
        enabled = client_config.get('enabled', True)  # Default to True for backward compatibility
        if not enabled:
            print(f"Skipping client {client_id}: Client is disabled")
            return {
                'clientId': client_id,
                'status': 'skipped',
                'reason': 'Client is disabled'
            }
        
        # Check if token renewal should be skipped (idempotency check)
        token_expiry = client_config.get('tokenExpiry')
        if should_skip_renewal(token_expiry):
            print(f"Skipping client {client_id}: Token still valid until {token_expiry}")
            return {
                'clientId': client_id,
                'status': 'skipped',
                'reason': f'Token still valid until {token_expiry}'
            }
        
        # Check if client has PIN and TOTP secret in config
        pin = client_config.get('pin')
        totp_secret = client_config.get('totpSecret')
        
        if not pin or not totp_secret:
            print(f"Skipping client {client_id}: Missing PIN or TOTP secret in config")
            return {
                'clientId': client_id,
                'status': 'skipped',
                'reason': 'Missing PIN or TOTP secret in config'
            }
        
        # Generate TOTP code
        totp_code = get_totp_code(totp_secret)
        
        # Renew token via Dhan API
        print(f"Renewing token for client: {client_id}")
        token_response = renew_token(client_id, pin, totp_code)
        
        # Update client config using dedicated function
        update_client_config(
            env=env,
            client_id=client_id,
            token=token_response['accessToken'],
            expiry=token_response['expiryTime']
        )
        
        expiry = token_response.get('expiryTime', 'unknown')
        print(f"Token renewed for {client_id}. Expiry: {expiry}")
        
        return {
            'clientId': client_id,
            'status': 'success',
            'expiry': expiry
        }
        
    except Exception as e:
        # Requirement 2.7, 9.2: Continue processing remaining clients after errors
        error_msg = str(e)
        if "not found" in error_msg.lower():
            print(f"Skipping client {client_id}: {error_msg}")
            return {
                'clientId': client_id,
                'status': 'skipped',
                'reason': error_msg
            }
        else:
            print(f"ERROR: Failed to renew token for {client_id}: {error_msg}")
            return {
                'clientId': client_id,
                'status': 'failed',
                'error': error_msg
            }

def lambda_handler(event, context):
    """
    Main Lambda handler for token renewal.
    
    Process flow:
    1. Read environment from Parameter Store
    2. Get trading calendar
    3. Check if today is a trading day (skip if not)
    4. Get list of all clients
    5. Process each client (enabled clients only)
    6. Continue processing remaining clients after errors
    7. Log summary with success/failed/skipped counts
    8. Return status code and summary
    
    Security: Never logs sensitive data (PIN, TOTP secret, access token)
    Requirements: 1.7, 2.7, 9.1, 9.2, 9.3, 9.6
    
    Args:
        event: Lambda event (not used)
        context: Lambda context (not used)
    
    Returns:
        dict: Response with statusCode and body containing summary
    """
    try:
        logger.info("Token renewal Lambda started")
        
        # Read environment using dedicated function
        env = get_environment()
        
        # Get trading calendar
        calendar = get_trading_calendar()
        
        # Check if today is a trading day (use IST timezone)
        ist = pytz.timezone('Asia/Kolkata')
        today = datetime.now(ist)
        
        if not is_trading_day(calendar, today):
            message = f"Token renewal skipped: {today.strftime('%Y-%m-%d')} is not a trading day"
            logger.info(message)
            return {
                'statusCode': 200,
                'body': json.dumps({
                    'message': message,
                    'date': today.strftime('%Y-%m-%d'),
                    'environment': env
                })
            }
        
        # Get client list using dedicated function
        client_ids = get_client_list(env)
        
        if not client_ids:
            message = "No clients found to process"
            logger.info(message)
            return {
                'statusCode': 200,
                'body': json.dumps({
                    'message': message,
                    'environment': env,
                    'total': 0,
                    'success': 0,
                    'failed': 0,
                    'skipped': 0
                })
            }
        
        logger.info(f"Processing {len(client_ids)} clients for token renewal")
        
        # Requirement 1.7: Process only enabled clients
        # Requirement 2.7, 9.2: Continue processing remaining clients after errors
        results = []
        for client_id in client_ids:
            result = renew_token_for_client(client_id, env)
            results.append(result)
        
        # Requirement 9.3: Log summary with success count and failure count
        success_count = sum(1 for r in results if r['status'] == 'success')
        failed_count = sum(1 for r in results if r['status'] == 'failed')
        skipped_count = sum(1 for r in results if r['status'] == 'skipped')
        
        summary = (
            f"Token renewal complete: "
            f"{success_count} success, "
            f"{failed_count} failed, "
            f"{skipped_count} skipped "
            f"(total: {len(client_ids)})"
        )
        logger.info(summary)
        
        # Log failed clients for visibility
        if failed_count > 0:
            failed_clients = [r['clientId'] for r in results if r['status'] == 'failed']
            logger.error(f"Failed clients: {', '.join(failed_clients)}")
        
        # Requirement 9.3: Return status code and summary
        return {
            'statusCode': 200,
            'body': json.dumps({
                'message': 'Token renewal complete',
                'environment': env,
                'date': today.strftime('%Y-%m-%d'),
                'total': len(client_ids),
                'success': success_count,
                'failed': failed_count,
                'skipped': skipped_count,
                'results': results
            })
        }
        
    except Exception as e:
        timestamp = datetime.now(pytz.timezone('Asia/Kolkata')).isoformat()
        error_msg = f"CRITICAL ERROR in token renewal Lambda: {str(e)}"
        logger.error(f"{error_msg}, timestamp={timestamp}")
        
        # Return error response
        return {
            'statusCode': 500,
            'body': json.dumps({
                'message': 'Token renewal failed',
                'error': str(e),
                'timestamp': timestamp
            })
        }
