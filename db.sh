#!/usr/bin/env bash
set -euo pipefail

# ---------- settings (change if needed) ----------
VPC_NAME="eks-vpc"
REGION="us-east-1"
DB_ID="novabank-db"
DB_NAME="bank"
DB_USER="bank"
# The password is never stored in this file. Set it in your shell first:
#   read -rs DB_PASS && export DB_PASS
DB_PASS="${DB_PASS:?Set DB_PASS first:  read -rs DB_PASS && export DB_PASS}"
DB_CLASS="db.t3.micro"
DB_STORAGE=20
PG_MAJOR=16
SG_NAME="novabank-rds-sg"
SUBNET_GROUP="novabank-db-subnets"

MY_IP=""
# --------------------------------------------------

export AWS_DEFAULT_REGION="$REGION"
export AWS_PAGER=""

echo "==> Finding VPC named $VPC_NAME"
VPC_ID=$(aws ec2 describe-vpcs --filters Name=tag:Name,Values="$VPC_NAME" --query 'Vpcs[0].VpcId' --output text)
if [ "$VPC_ID" = "None" ] || [ -z "$VPC_ID" ]; then
  echo "ERROR: no VPC named $VPC_NAME in $REGION (create EKS with Terraform first)" >&2; exit 1
fi
VPC_CIDR=$(aws ec2 describe-vpcs --vpc-ids "$VPC_ID" --query 'Vpcs[0].CidrBlock' --output text)
echo "    VPC:  $VPC_ID ($VPC_CIDR)"

echo "==> Finding public subnets (route 0.0.0.0/0 -> internet gateway)"
PUBLIC_SUBNETS=$(aws ec2 describe-route-tables \
  --filters Name=vpc-id,Values="$VPC_ID" Name=route.gateway-id,Values='igw-*' \
  --query 'RouteTables[].Associations[].SubnetId' --output text | tr '\t' '\n' | grep -v '^None$' | sort -u || true)

if [ -z "$PUBLIC_SUBNETS" ]; then
  echo "ERROR: no public subnets found in $VPC_ID" >&2; exit 1
fi

# One subnet per availability zone
declare -A BY_AZ=()
for s in $PUBLIC_SUBNETS; do
  az=$(aws ec2 describe-subnets --subnet-ids "$s" --query 'Subnets[0].AvailabilityZone' --output text)
  [ -z "${BY_AZ[$az]:-}" ] && BY_AZ[$az]="$s"
done
SUBNETS="${BY_AZ[*]}"
echo "    Using: $SUBNETS  (AZs: ${!BY_AZ[*]})"
if [ "${#BY_AZ[@]}" -lt 2 ]; then
  echo "ERROR: RDS needs public subnets in at least 2 availability zones" >&2; exit 1
fi

if [ -z "$MY_IP" ]; then
  MY_IP=$(curl -s https://checkip.amazonaws.com | tr -d '[:space:]')
fi
echo "    Your IP:    $MY_IP"

echo "==> Security group $SG_NAME"
RDS_SG=$(aws ec2 describe-security-groups \
  --filters Name=vpc-id,Values="$VPC_ID" Name=group-name,Values="$SG_NAME" \
  --query 'SecurityGroups[0].GroupId' --output text)
if [ "$RDS_SG" = "None" ]; then
  RDS_SG=$(aws ec2 create-security-group --group-name "$SG_NAME" \
    --description "NovaBank RDS PostgreSQL" --vpc-id "$VPC_ID" --query GroupId --output text)
  echo "    created $RDS_SG"
else
  echo "    reusing $RDS_SG"
fi

add_rule() {
  aws ec2 authorize-security-group-ingress --group-id "$RDS_SG" "$@" >/dev/null 2>&1 \
    && echo "    rule added: $*" || echo "    rule exists: $*"
}
# Everything inside eks-vpc (EKS nodes and pods) can reach the database
add_rule --ip-permissions "IpProtocol=tcp,FromPort=5432,ToPort=5432,IpRanges=[{CidrIp=$VPC_CIDR,Description=eks-vpc}]"
add_rule --ip-permissions "IpProtocol=tcp,FromPort=5432,ToPort=5432,IpRanges=[{CidrIp=$MY_IP/32,Description=my-desktop}]"

echo "==> DB subnet group $SUBNET_GROUP"
# shellcheck disable=SC2086
if aws rds describe-db-subnet-groups --db-subnet-group-name "$SUBNET_GROUP" >/dev/null 2>&1; then
  aws rds modify-db-subnet-group --db-subnet-group-name "$SUBNET_GROUP" --subnet-ids $SUBNETS >/dev/null
  echo "    updated"
else
  aws rds create-db-subnet-group --db-subnet-group-name "$SUBNET_GROUP" \
    --db-subnet-group-description "NovaBank public subnets" --subnet-ids $SUBNETS >/dev/null
  echo "    created"
fi

echo "==> Latest PostgreSQL $PG_MAJOR version"
PG_VERSION=$(aws rds describe-db-engine-versions --engine postgres \
  --query "DBEngineVersions[?starts_with(EngineVersion, '${PG_MAJOR}.')].EngineVersion" --output text \
  | tr '\t' '\n' | sort -V | tail -1)
echo "    $PG_VERSION"

echo "==> RDS instance $DB_ID"
if aws rds describe-db-instances --db-instance-identifier "$DB_ID" >/dev/null 2>&1; then
  echo "    already exists, skipping create"
else
  aws rds create-db-instance \
    --db-instance-identifier "$DB_ID" \
    --engine postgres --engine-version "$PG_VERSION" \
    --db-instance-class "$DB_CLASS" \
    --allocated-storage "$DB_STORAGE" --storage-type gp3 \
    --db-name "$DB_NAME" \
    --master-username "$DB_USER" --master-user-password "$DB_PASS" \
    --db-subnet-group-name "$SUBNET_GROUP" \
    --vpc-security-group-ids "$RDS_SG" \
    --publicly-accessible \
    --no-multi-az \
    --backup-retention-period 0 \
    --no-deletion-protection \
    --no-auto-minor-version-upgrade >/dev/null
  echo "    creating... (about 5-10 minutes)"
fi

aws rds wait db-instance-available --db-instance-identifier "$DB_ID"

ENDPOINT=$(aws rds describe-db-instances --db-instance-identifier "$DB_ID" \
  --query 'DBInstances[0].Endpoint.Address' --output text)

cat <<EOF

==================== RDS READY ====================
Endpoint : $ENDPOINT
Port     : 5432
Database : $DB_NAME
User     : $DB_USER
Password : (the DB_PASS value you set; not printed)

DBeaver  : Host=$ENDPOINT  Port=5432  Database=$DB_NAME
Test     : psql "host=$ENDPOINT port=5432 dbname=$DB_NAME user=$DB_USER sslmode=require"

Backend manifest (k8s-simple/3-backend.yaml):
  sed -i 's#value: .*rds\.amazonaws\.com.*#value: $ENDPOINT#' k8s-simple/3-backend.yaml

If your public IP changes later:
  aws ec2 authorize-security-group-ingress --group-id $RDS_SG --region $REGION \\
    --protocol tcp --port 5432 --cidr \$(curl -s https://checkip.amazonaws.com)/32
===================================================
EOF