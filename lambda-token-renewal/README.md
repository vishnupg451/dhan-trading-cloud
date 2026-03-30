# Lambda Function for Daily Token Renewal

## Overview
Simple Python Lambda function to renew Dhan API tokens daily using TOTP authentication.

## Files

- `lambda_function.py` - Main Lambda handler
- `requirements.txt` - Python dependencies
- `template.yaml` - AWS SAM template for deployment

## Configuration (Environment Variables)

| Variable | Description | Required |
|----------|-------------|----------|
| `DHAN_CLIENT_ID` | Your Dhan client ID | Yes |
| `DHAN_PIN` | Your Dhan PIN (6 digits) | Yes |
| `DHAN_TOTP_SECRET` | TOTP secret (base32 encoded) | Yes |
| `PARAMETER_STORE_PATH` | Parameter Store path to update | No (default: `/dhan-trading/prod/token`) |

## Deployment

### Prerequisites
- AWS CLI configured
- AWS SAM CLI installed (optional)
- TOTP secret in base32 format
- `uv` installed for packaging

### Package Lambda

```powershell
# Navigate to lambda directory
cd lambda-token-renewal

# Create temporary build directory
New-Item -ItemType Directory -Force -Path build
cd build

# Install dependencies using uv (faster than pip)
uv pip install -r ../requirements.txt --target .

# Copy Lambda function
Copy-Item ../lambda_function.py .

# Create zip
Compress-Archive -Path * -DestinationPath ../lambda-token-renewal.zip -Force

# Clean up
cd ..
Remove-Item -Recurse -Force build
```

### Deploy

```bash
# Using SAM
sam build
sam deploy --guided

# Or using AWS CLI directly
aws lambda create-function \
  --function-name dhan-token-renewal \
  --runtime python3.11 \
  --role arn:aws:iam::ACCOUNT_ID:role/lambda-token-renewal-role \
  --handler lambda_function.lambda_handler \
  --zip-file fileb://lambda-token-renewal.zip \
  --timeout 60 \
  --memory-size 128 \
  --environment Variables="{DHAN_CLIENT_ID=1000000001,DHAN_PIN=111111,DHAN_TOTP_SECRET=YOUR_BASE32_SECRET}"

# Update existing function
aws lambda update-function-code \
  --function-name dhan-token-renewal \
  --zip-file fileb://lambda-token-renewal.zip
```

## Trigger

The Lambda is configured to run daily at 7:00 AM IST (UTC+5:30) via CloudWatch Events.

Schedule: `cron(0 1 * * ? *)` (1:00 AM UTC)

## Security Notes

- TOTP secret is stored as a SecureString in Parameter Store
- Lambda execution role has minimal permissions (SSM write only)
- Consider using AWS Secrets Manager for production

## Testing

### Test Locally (with AWS credentials configured)

```bash
python -m venv venv
source venv/bin/activate  # Windows: venv\Scripts\activate
pip install -r requirements.txt

# Set environment variables
export DHAN_CLIENT_ID=1000000001
export DHAN_PIN=111111
export DHAN_TOTP_SECRET=YOUR_BASE32_SECRET

python lambda_function.py
```

### Test in AWS Console

1. Go to Lambda console
2. Select `dhan-token-renewal` function
3. Click "Test" button
4. Use default event template

## Expected Response

```json
{
  "statusCode": 200,
  "body": "{\"message\": \"Token renewed successfully\", \"clientId\": \"1000000401\", \"expiry\": \"2026-02-25T00:00:00.000\"}"
}
```

## Troubleshooting

### Common Issues

1. **TOTP Mismatch**: Ensure TOTP secret is correctly base32 encoded
2. **Permission Denied**: Verify Lambda role has SSM write permissions
3. **API Error**: Check Dhan API endpoint and credentials

### Logs

Check CloudWatch Logs for detailed error messages:
- Log group: `/aws/lambda/dhan-token-renewal`
- Filter by `ERROR` for issues
