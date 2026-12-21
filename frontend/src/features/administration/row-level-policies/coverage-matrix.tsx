import { useCustom } from "@refinedev/core";

import { customResult } from "@/shared/hooks/use-custom-result";
import { API_URL } from "@/shared/api/constants";
import { Badge } from "@/shared/ui/badge";
import {
  Card,
  CardContent,
  CardDescription,
  CardHeader,
  CardTitle,
} from "@/shared/ui/card";
import {
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableHeader,
  TableRow,
} from "@/shared/ui/table";
import { cn } from "@/shared/lib/utils";
import { ACTIONS, actionLabel, type CoverageResponse } from "@/domains/row-level-policy/types";
import { LIFT_ROW } from "@/shared/lib/row-lift";

/**
 * Bảng cho biết vai nào có phạm vi dữ liệu trên tài nguyên nào, theo từng hành động.
 * Tài nguyên mặc định `FULL` mà vai không có phạm vi thì vai đó thấy hết dữ liệu, ô tô đỏ.
 * Tài nguyên mặc định `NONE` mà không có phạm vi thì vai không thấy gì, chỉ ghi chú.
 */
export function CoverageMatrix() {
  const { result, query } = useCustom<CoverageResponse>({
    url: `${API_URL}/row_level_policies/coverage`,
    method: "get",
  });

  // Query chưa có dữ liệu trả về object rỗng, không phải undefined, nên phải qua `customResult`.
  const coverage = customResult(result?.data, "resources");

  if (query.isLoading) {
    return null;
  }

  if (!coverage || coverage.resources.length === 0) {
    return (
      <Card>
        <CardHeader>
          <CardTitle>Độ phủ</CardTitle>
          <CardDescription>
            Chưa có tài nguyên nào được giới hạn theo phạm vi dữ liệu.
          </CardDescription>
        </CardHeader>
      </Card>
    );
  }

  const roles = [...new Set(coverage.resources.flatMap((resource) =>
    resource.cells.map((cell) => cell.role)))];

  return (
    <Card>
      <CardHeader>
        <CardTitle>Độ phủ</CardTitle>
        <CardDescription>
          Vai trò chưa có phạm vi thì theo mặc định của từng tài nguyên. Ô đỏ
          là vai trò đang không bị giới hạn gì.
        </CardDescription>
      </CardHeader>
      <CardContent className="space-y-6">
        {coverage.resources.map((resource) => (
          <div key={resource.resource} className="space-y-2">
            <div className="flex flex-wrap items-center gap-2">
              <span className="font-medium">{resource.resource}</span>
              <Badge
                variant={resource.defaultScope === "FULL" ? "secondary" : "outline"}
              >
                mặc định: {resource.defaultScope === "FULL"
                  ? "thấy tất cả"
                  : "không thấy gì"}
              </Badge>
            </div>

            <div className="overflow-x-auto">
              <Table>
                <TableHeader>
                  <TableRow>
                    <TableHead className="w-[11.25rem]">Vai trò</TableHead>
                    {ACTIONS.map((action) => (
                      <TableHead key={action}>{actionLabel(action)}</TableHead>
                    ))}
                  </TableRow>
                </TableHeader>
                <TableBody>
                  {roles.map((role) => (
                    <TableRow key={role} className={cn("group/row", LIFT_ROW)}>
                      <TableCell className="font-mono text-xs">{role}</TableCell>
                      {ACTIONS.map((action) => {
                        const cell = resource.cells.find(
                          (candidate) =>
                            candidate.role === role && candidate.action === action
                        );
                        return (
                          <TableCell key={action}>
                            <RiskBadge risk={cell?.risk} />
                          </TableCell>
                        );
                      })}
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
          </div>
        ))}
      </CardContent>
    </Card>
  );
}

function RiskBadge({ risk }: { risk: string | undefined }) {
  if (risk === "OK") {
    return <Badge variant="outline">có phạm vi</Badge>;
  }
  if (risk === "CLOSED") {
    // Mặc định chặn hết, không cần thêm phạm vi để sửa.
    return (
      <Badge variant="outline" className="text-muted-foreground">
        không dòng nào
      </Badge>
    );
  }
  return (
    <Badge
      className={cn(
        "bg-destructive/10 text-destructive border-destructive/30",
        "border"
      )}
      variant="outline"
    >
      không giới hạn
    </Badge>
  );
}
