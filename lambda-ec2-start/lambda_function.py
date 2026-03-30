"""
Lambda function to start EC2 instance on trading days.

This function:
1. Checks if today is a trading day using the trading calendar
2. If yes, starts the configured EC2 instance
3. Logs the operation and any errors
"""

import json
import logging
from datetime import datetime
from typing import Dict, Any

import boto3
import pytz

# Configure logging
logger = logging.getLogger()
logger.setLevel(logging.INFO)

# AWS clients
ssm_client = boto3.client('ssm')
ec2_client = boto3.client('ec2')

# Timezone for IST
IST = pytz.timezone('Asia/Kolkata')


def lambda_handler(event: Dict[str, Any], context: Any) -> Dict[str, Any]:
    """
    Main Lambda handler for EC2 start operation.
    
    Args:
        event: Lambda event (not used)
        context: Lambda context
        
    Returns:
        Response with status code and message
    """
    try:
        logger.info("EC2 Start Lambda triggered")
        
        # Get current date in IST
        now_ist = datetime.now(IST)
        current_date = now_ist.date()
        
        logger.info(f"Current date (IST): {current_date}")
        
        # Check if today is a trading day
        if not is_trading_day(current_date):
            logger.info(f"Skipping EC2 start - {current_date} is not a trading day")
            return {
                'statusCode': 200,
                'body': json.dumps({
                    'message': 'Skipped - not a trading day',
                    'date': str(current_date)
                })
            }
        
        # Get EC2 instance ID
        instance_id = get_ec2_instance_id()
        logger.info(f"EC2 instance ID: {instance_id}")
        
        # Start EC2 instance
        start_ec2_instance(instance_id)
        
        logger.info(f"Successfully started EC2 instance: {instance_id}")
        
        return {
            'statusCode': 200,
            'body': json.dumps({
                'message': 'EC2 instance started successfully',
                'instanceId': instance_id,
                'date': str(current_date)
            })
        }
        
    except Exception as e:
        logger.error(f"Error in EC2 start Lambda: {str(e)}", exc_info=True)
        return {
            'statusCode': 500,
            'body': json.dumps({
                'message': 'Error starting EC2 instance',
                'error': str(e)
            })
        }


def get_trading_calendar() -> Dict[str, Any]:
    """
    Retrieve trading calendar from Parameter Store.
    
    Returns:
        Trading calendar as dictionary
    """
    try:
        response = ssm_client.get_parameter(
            Name='/dhan-trading/global/trading-calendar',
            WithDecryption=False
        )
        
        calendar_json = response['Parameter']['Value']
        return json.loads(calendar_json) if calendar_json else {}
        
    except Exception as e:
        logger.error(f"Error reading trading calendar: {str(e)}")
        raise


def is_trading_day(date: datetime.date) -> bool:
    """
    Check if the given date is a trading day.
    
    Args:
        date: Date to check
        
    Returns:
        True if trading day, False otherwise
    """
    try:
        calendar = get_trading_calendar()
        
        year_str = str(date.year)
        month_str = f"{date.month:02d}"
        day_str = f"{date.day:02d}"
        
        # Navigate calendar structure: year -> month -> day
        if year_str not in calendar:
            logger.info(f"Year {year_str} not in calendar")
            return False
            
        if month_str not in calendar[year_str]:
            logger.info(f"Month {month_str} not in calendar")
            return False
            
        if day_str not in calendar[year_str][month_str]:
            logger.info(f"Day {day_str} not in calendar")
            return False
        
        day_config = calendar[year_str][month_str][day_str]
        is_trading = day_config.get('trading', False)
        
        logger.info(f"Date {date}: trading={is_trading}")
        return is_trading
        
    except Exception as e:
        logger.error(f"Error checking trading day: {str(e)}")
        return False


def get_ec2_instance_id() -> str:
    """
    Retrieve EC2 instance ID from Parameter Store.
    
    Returns:
        EC2 instance ID
        
    Raises:
        Exception: If parameter not found or cannot be read
    """
    try:
        response = ssm_client.get_parameter(
            Name='/dhan-trading/global/ec2-instance-id',
            WithDecryption=False
        )
        
        instance_id = response['Parameter']['Value']
        
        if not instance_id:
            raise Exception("EC2 instance ID is empty in Parameter Store")
            
        return instance_id
        
    except ssm_client.exceptions.ParameterNotFound:
        logger.error("Parameter /dhan-trading/global/ec2-instance-id not found")
        raise Exception("EC2 instance ID not configured in Parameter Store")
    except Exception as e:
        logger.error(f"Error reading EC2 instance ID: {str(e)}")
        raise


def start_ec2_instance(instance_id: str) -> None:
    """
    Start the EC2 instance.
    
    Args:
        instance_id: EC2 instance ID to start
        
    Raises:
        Exception: If instance not found, permission denied, or other EC2 API errors
    """
    try:
        response = ec2_client.start_instances(InstanceIds=[instance_id])
        
        logger.info(f"EC2 start response: {response}")
        
        # Check current state
        current_state = response['StartingInstances'][0]['CurrentState']['Name']
        logger.info(f"EC2 instance {instance_id} current state: {current_state}")
        
    except ec2_client.exceptions.ClientError as e:
        error_code = e.response['Error']['Code']
        
        if error_code == 'InvalidInstanceID.NotFound':
            logger.error(f"EC2 instance not found: {instance_id}")
            raise Exception(f"EC2 instance not found: {instance_id}")
        elif error_code == 'UnauthorizedOperation':
            logger.error(f"Permission denied to start EC2 instance: {instance_id}")
            raise Exception(f"Permission denied to start EC2 instance: {instance_id}")
        else:
            logger.error(f"EC2 API error ({error_code}): {str(e)}")
            raise Exception(f"EC2 API error: {error_code}")
            
    except Exception as e:
        logger.error(f"Unexpected error starting EC2 instance {instance_id}: {str(e)}")
        raise
