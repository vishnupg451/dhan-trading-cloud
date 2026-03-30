# Security Master Download Lambda

Downloads Dhan security master CSV files and uploads to S3.

## Trigger
CloudWatch Events - Daily at 8:00 AM IST (2:30 AM UTC)

## What it does
1. Checks trading calendar - skips on non-trading days
2. Downloads compact and detailed CSV from Dhan
3. Uploads to S3 with date-stamped and latest keys
4. Updates Parameter Store with S3 path

## S3 Structure
```
master-files/
  security-master-2026-03-16.csv
  security-master-latest.csv
  security-master-detailed-2026-03-16.csv
  security-master-detailed-latest.csv
```

## Parameter Store
- `/dhan-trading/global/s3-bucket-name` - S3 bucket name (required)
- `/dhan-trading/global/security-master-path` - updated after download
- `/dhan-trading/global/security-master-date` - updated after download

## IAM Permissions Required
- `ssm:GetParameter` on `/dhan-trading/*`
- `ssm:PutParameter` on `/dhan-trading/global/security-master-*`
- `s3:PutObject` on `{bucket}/master-files/*`

## Deploy
```bash
pip install -r requirements.txt -t .
zip -r lambda-security-master.zip .
aws lambda create-function \
  --function-name dhan-security-master-download \
  --runtime python3.11 \
  --handler lambda_function.lambda_handler \
  --zip-file fileb://lambda-security-master.zip \
  --role arn:aws:iam::ACCOUNT_ID:role/LAMBDA_ROLE \
  --timeout 120 \
  --memory-size 256
```
