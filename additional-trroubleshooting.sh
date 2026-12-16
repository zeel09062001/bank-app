aws sts get-caller-identity --query Arn --output text

aws eks describe-cluster --name demoeks --region us-east-1 --query cluster.accessConfig
aws eks list-access-entries --cluster-name demoeks --region us-east-1


aws eks create-access-entry --cluster-name demoeks --region us-east-1 \
  --principal-arn arn:aws:iam::175157388210:user/mine-jenkins

aws eks associate-access-policy --cluster-name demoeks --region us-east-1 \
  --principal-arn arn:aws:iam::175157388210:user/mine-jenkins \
  --policy-arn arn:aws:eks::aws:cluster-access-policy/AmazonEKSClusterAdminPolicy \
  --access-scope type=cluster
