"""
Lambda function to download Dhan security master CSV and upload to S3.

This function:
1. Checks if today is a trading day using the trading calendar
2. Downloads the security master CSV from Dhan API
3. Uploads to S3 with date-stamped and latest keys
4. Updates Parameter Store with the S3 path
"""

import json
import logging
from datetime import datetime
from typing import Dict, Any

import boto3
import pytz
import urllib.request

# Configure logging
logger = logging.getLogger()
logger.setLevel(logging.INFO)

# AWS clients
ssm_client = boto3.client('ssm')
s3_client = boto3.client('s3')

# Timezone for IST
IST = pytz.timezone('Asia/Kolkata')

# Dhan security master URLs
COMPACT_URL = "https://images.dhan.co/api-data/api-scrip-master.csv"
DETAILED_URL = "https://images.dhan.co/api-data/api-scrip-master-detailed.csv"


def lambda_handler(event: Dict[str, Any], context: Any) -> Dict[str, Any]:
    """Main Lambda handler for security master download."""
    try:
        logger.info("Security Master Download Lambda triggered")

        now_ist = datetime.now(IST)
        current_date = now_ist.date()
        date_str = current_date.strftime("%Y-%m-%d")

        logger.info(f"Current date (IST): {current_date}")

        # Check if today is a trading day
        if not is_trading_day(current_date):
            logger.info(f"Skipping security master download - {current_date} is not a trading day")
            return {
                'statusCode': 200,
                'body': json.dumps({
                    'message': 'Skipped - not a trading day',
                    'date': date_str
                })
            }

        # Get S3 bucket name from Parameter Store
        bucket_name = get_parameter('/dhan-trading/global/s3-bucket-name', decrypt=False)
        logger.info(f"S3 bucket: {bucket_name}")

        results = {}

        # Download and upload compact version
        try:
            compact_data = download_file(COMPACT_URL)
            compact_size = len(compact_data)
            logger.info(f"Downloaded compact security master: {compact_size} bytes")

            compact_date_key = f"master-files/security-master-{date_str}.csv"
            compact_latest_key = "master-files/security-master-latest.csv"

            upload_to_s3(bucket_name, compact_date_key, compact_data, "text/csv")
            upload_to_s3(bucket_name, compact_latest_key, compact_data, "text/csv")

            results['compact'] = {
                'status': 'success',
                'size': compact_size,
                'key': compact_date_key
            }
            logger.info(f"Uploaded compact security master to s3://{bucket_name}/{compact_date_key}")
        except Exception as e:
            logger.error(f"Failed to download/upload compact security master: {str(e)}")
            results['compact'] = {'status': 'failed', 'error': str(e)}

        # Download and upload detailed version
        try:
            detailed_data = download_file(DETAILED_URL)
            detailed_size = len(detailed_data)
            logger.info(f"Downloaded detailed security master: {detailed_size} bytes")

            detailed_date_key = f"master-files/security-master-detailed-{date_str}.csv"
            detailed_latest_key = "master-files/security-master-detailed-latest.csv"

            upload_to_s3(bucket_name, detailed_date_key, detailed_data, "text/csv")
            upload_to_s3(bucket_name, detailed_latest_key, detailed_data, "text/csv")

            results['detailed'] = {
                'status': 'success',
                'size': detailed_size,
                'key': detailed_date_key
            }
            logger.info(f"Uploaded detailed security master to s3://{bucket_name}/{detailed_date_key}")
        except Exception as e:
            logger.error(f"Failed to download/upload detailed security master: {str(e)}")
            results['detailed'] = {'status': 'failed', 'error': str(e)}

        # Update Parameter Store with latest S3 path
        try:
            update_parameter(
                '/dhan-trading/global/security-master-path',
                f"s3://{bucket_name}/master-files/security-master-latest.csv"
            )
            update_parameter(
                '/dhan-trading/global/security-master-date',
                date_str
            )
        except Exception as e:
            logger.error(f"Failed to update Parameter Store: {str(e)}")

        success_count = sum(1 for r in results.values() if r.get('status') == 'success')
        fail_count = sum(1 for r in results.values() if r.get('status') == 'failed')

        logger.info(f"Security master download complete: {success_count} success, {fail_count} failed")

        return {
            'statusCode': 200,
            'body': json.dumps({
                'message': 'Security master download complete',
                'date': date_str,
                'results': results
            })
        }

    except Exception as e:
        logger.error(f"Error in Security Master Download Lambda: {str(e)}", exc_info=True)
        return {
            'statusCode': 500,
            'body': json.dumps({
                'message': 'Error downloading security master',
                'error': str(e)
            })
        }


def get_parameter(name: str, decrypt: bool = True) -> str:
    """Read a parameter from Parameter Store."""
    try:
        response = ssm_client.get_parameter(Name=name, WithDecryption=decrypt)
        return response['Parameter']['Value']
    except Exception as e:
        logger.error(f"Error reading parameter {name}: {str(e)}")
        raise


def update_parameter(name: str, value: str) -> None:
    """Write a parameter to Parameter Store."""
    ssm_client.put_parameter(
        Name=name,
        Value=value,
        Type='String',
        Overwrite=True
    )


def get_trading_calendar() -> Dict[str, Any]:
    """Retrieve trading calendar from Parameter Store."""
    calendar_json = get_parameter('/dhan-trading/global/trading-calendar', decrypt=False)
    return json.loads(calendar_json) if calendar_json else {}


def is_trading_day(date) -> bool:
    """Check if the given date is a trading day."""
    try:
        calendar = get_trading_calendar()

        year_str = str(date.year)
        month_str = f"{date.month:02d}"
        day_str = f"{date.day:02d}"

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


def download_file(url: str) -> bytes:
    """Download a file from URL and return bytes."""
    req = urllib.request.Request(url, headers={'User-Agent': 'DhanTradingCloud/1.0'})
    with urllib.request.urlopen(req, timeout=60) as response:
        return response.read()


def upload_to_s3(bucket: str, key: str, data: bytes, content_type: str) -> None:
    """Upload data to S3."""
    s3_client.put_object(
        Bucket=bucket,
        Key=key,
        Body=data,
        ContentType=content_type
    )
