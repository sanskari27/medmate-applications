import { useLocation, useNavigate } from "react-router-dom";
import { Box, Button, Heading, Stack, Text } from "@medmate/ui";
import { IconPlus } from "@/components/atoms/Icon";
import { canOpenBilling } from "@/libs/utils/billingUtils/model";
import { useAppDispatch, useAppSelector } from "@/store/hooks";
import { useAuthState } from "@/store/slices/auth";
import { saleCleared, saleHasData, selectBilling } from "@/store/slices/billing";

type NewSaleState = { confirmNewSale?: boolean } | null;

export function NewSaleButton() {
  const dispatch = useAppDispatch();
  const navigate = useNavigate();
  const location = useLocation();
  const { session } = useAuthState();
  const cart = useAppSelector(selectBilling);
  const open = canOpenBilling(session?.account.pharmacyRole, session?.account.permissions);
  const ask =
    location.pathname === "/billing" &&
    Boolean((location.state as NewSaleState)?.confirmNewSale) &&
    saleHasData(cart);

  if (!open) return null;

  function start() {
    navigate("/billing", { state: { confirmNewSale: saleHasData(cart) } });
  }

  function keep() {
    navigate("/billing", { replace: true, state: null });
  }

  function discard() {
    dispatch(saleCleared());
    keep();
  }

  return (
    <>
      <Button
        type="button"
        variant="primary"
        className="ml-auto shrink-0 !text-white max-[767px]:h-11"
        onClick={start}
      >
        <IconPlus size={16} />
        New Sale
      </Button>
      {ask ? (
        <Box
          className="fixed inset-0 z-[100] grid place-items-center bg-[#10301d66] p-6"
          onClick={keep}
        >
          <Stack
            role="dialog"
            aria-modal="true"
            aria-label="Discard current bill?"
            aria-labelledby="new-sale-title"
            className="w-full max-w-[420px] gap-3 rounded-lg bg-paper p-5 shadow-pop"
            onClick={(event) => event.stopPropagation()}
          >
            <Heading id="new-sale-title" level={3}>
              Discard current bill?
            </Heading>
            <Text>The billing page already has a sale in progress.</Text>
            <Stack direction="row" justify="end" gap={2}>
              <Button type="button" variant="ghost" onClick={keep}>
                Continue
              </Button>
              <Button type="button" variant="rose" onClick={discard}>
                Discard
              </Button>
            </Stack>
          </Stack>
        </Box>
      ) : null}
    </>
  );
}
