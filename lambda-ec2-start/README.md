# Lambda EC2 Start Function

This Lambda function automatically starts the EC2 instance on trading days at the configured time.

## Functionality

1. Checks if today is a trading day using the trading calendar from Parameter Store
2. If yes, starts the configured EC2 instance
3. If no, skips execution and logs the skip event
4. Handles errors gracefully and logs all operations

## Configuration

### Parameter Store Requirements

- `/dhan-trading/global/trading-calendar` - Trading calendar JSON
- `/dhan-trading/global/ec2-instance-id` - EC2 instance ID to start

### IAM Permissions Required

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": [
        "ssm:GetParameter"
      ],
      "Resource": [
        "arn:aws:ssm:*:*:parameter/dhan-trading/global/trading-calendar",
        "arn:aws:ssm:*:*:parameter/dhan-trading/global/ec2-instance-id"
      ]
    },
    {
      "Effect": "Allow",
      "Action": [
        "ec2:StartInstances",
        "ec2:DescribeInstances"
      ],
      "Resource": "*"
    },
    {
      "Effect": "Allow",
      "Action": [
        "logs:CreateLogGroup",
        "logs:CreateLogStream",
        "logs:PutLogEvents"
      ],
      "Resource": "arn:aws:logs:*:*:*"
    }
  ]
}
```

## Deployment

### Package Lambda

```powershell
# Navigate to lambda directory
cd lambda-ec2-start

# Create temporary build directory
New-Item -ItemType Directory -Force -Path build
cd build

# Install dependencies using uv (faster than pip)
uv pip install -r ../requirements.txt --target .

# Copy Lambda function
Copy-Item ../lambda_function.py .

# Create zip
Compress-Archive -Path * -DestinationPath ../lambda-ec2-start.zip -Force

# Clean up
cd ..
Remove-Item -Recurse -Force build
```

### Deploy to AWS

```bash
aws lambda create-function \
  --function-name dhan-trading-ec2-start \
  --runtime python3.11 \
  --role arn:aws:iam::ACCOUNT_ID:role/lambda-ec2-start-role \
  --handler lambda_function.lambda_handler \
  --zip-file fileb://lambda-ec2-start.zip \
  --timeout 60 \
  --memory-size 128
```

### Update Existing Function

```bash
aws lambda update-function-code \
  --function-name dhan-trading-ec2-start \
  --zip-file fileb://lambda-ec2-start.zip
```

## EventBridge Schedule

Configure EventBridge rule to trigger at 9:00 AM IST (3:30 AM UTC):

```bash
aws events put-rule \
  --name dhan-trading-ec2-start \
  --schedule-expression "cron(30 3 * * ? *)" \
  --state ENABLED

aws events put-targets \
  --rule dhan-trading-ec2-start \
  --targets "Id"="1","Arn"="arn:aws:lambda:REGION:ACCOUNT_ID:function:dhan-trading-ec2-start"
```

## Testing

### Manual Invocation

```bash
aws lambda invoke \
  --function-name dhan-trading-ec2-start \
  --payload '{}' \
  response.json

cat response.json
```

### Check Logs

```bash
aws logs tail /aws/lambda/dhan-trading-ec2-start --follow
```

## Expected Behavior

### On Trading Day
- Reads trading calendar
- Confirms today is a trading day
- Starts EC2 instance
- Returns success response

### On Non-Trading Day
- Reads trading calendar
- Confirms today is NOT a trading day
- Skips EC2 start
- Returns skip response

## Error Handling

- Parameter Store read failures: Logged and raised
- EC2 API failures: Logged and raised
- Calendar parsing errors: Logged, returns False (skip start)
- All errors logged with full context
